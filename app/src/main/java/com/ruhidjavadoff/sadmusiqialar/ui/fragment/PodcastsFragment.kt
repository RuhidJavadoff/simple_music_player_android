package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build // YENİ İMPORT (startForegroundService üçün)
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout // BottomSheetBehavior üçün
import android.widget.SeekBar
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.chip.Chip
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.model.AudioResult
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentPodcastsBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.LayoutOnlineExpandedPlayerBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.LayoutOnlineMiniPlayerBinding
import com.ruhidjavadoff.sadmusiqialar.repository.ResultWrapper
import com.ruhidjavadoff.sadmusiqialar.service.OnlineAudioService
import com.ruhidjavadoff.sadmusiqialar.adapter.PodcastAdapter
// import com.ruhidjavadoff.sadmusiqialar.utils.BlurTransformation // Əgər istifadə edirsinizsə
import com.ruhidjavadoff.sadmusiqialar.viewmodel.PodcastsViewModel
import kotlinx.coroutines.flow.collectLatest // YENİ İMPORT (əgər əvvəl yox idisə)
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class PodcastsFragment : Fragment() {

    private var _binding: FragmentPodcastsBinding? = null
    private val binding get() = _binding!!

    private var _expandedPlayerBinding: LayoutOnlineExpandedPlayerBinding? = null
    private val expandedPlayerBinding get() = _expandedPlayerBinding

    private var _miniPlayerBinding: LayoutOnlineMiniPlayerBinding? = null
    private val miniPlayerBinding get() = _miniPlayerBinding

    private val viewModel: PodcastsViewModel by viewModels()
    private lateinit var podcastAdapter: PodcastAdapter
    private lateinit var bottomSheetBehavior: BottomSheetBehavior<FrameLayout>

    private val TAG = "PodcastsFragmentLog"

    private var onlineAudioService: OnlineAudioService? = null
    private var isServiceBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? OnlineAudioService.LocalBinder
            onlineAudioService = binder?.getService()
            isServiceBound = true
            Log.d(TAG, "OnlineAudioService bağlandı.")
            viewModel.setOnlineAudioService(onlineAudioService)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            onlineAudioService = null
            isServiceBound = false
            viewModel.setOnlineAudioService(null)
            Log.d(TAG, "OnlineAudioService ayrıldı.")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPodcastsBinding.inflate(inflater, container, false)
        Log.d(TAG, "onCreateView çağırıldı.")

        _miniPlayerBinding = binding.includedOnlineMiniPlayer
        val expandedPlayerRootViewInsideBottomSheet = binding.bottomSheetOnlineExpandedPlayer.getChildAt(0)
        if (expandedPlayerRootViewInsideBottomSheet != null) {
            _expandedPlayerBinding = LayoutOnlineExpandedPlayerBinding.bind(expandedPlayerRootViewInsideBottomSheet)
        } else {
            Log.e(TAG, "Genişlənmiş pleyer üçün layout (child view of FrameLayout) tapılmadı!")
            // Potensial olaraq burada default bir layout yükləyə və ya xətanı fərqli idarə edə bilərsiniz
        }
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated çağırıldı.")

        setupBottomSheet()
        setupRecyclerView()
        setupSwipeRefresh()
        observeViewModelStates() // Bu metodda dəyişiklik olacaq
        setupPlayerClickListeners()

        // İlkin UI vəziyyəti
        miniPlayerBinding?.root?.visibility = View.GONE
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN
    }

    override fun onStart() {
        super.onStart()
        // Servisə bağlanmaq üçün Intent
        // Xidmətin özü Fragment tərəfindən ACTION_START_PLAYBACK ilə başladılacaq.
        // Amma yenə də xidmətlə birbaşa əlaqə və UI yeniləmələri üçün bağlanmaq (bind) yaxşıdır.
        Intent(requireContext(), OnlineAudioService::class.java).also { intent ->
            try {
                requireActivity().bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
            } catch (e: SecurityException) {
                Log.e(TAG, "Servisə bağlanarkən SecurityException: ${e.message}")
                // Bu xəta adətən manifestdə servis düzgün elan edilmədikdə və ya icazə problemi olduqda baş verir
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isServiceBound) {
            try {
                requireActivity().unbindService(serviceConnection)
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "Servisdən ayrılarkən IllegalArgumentException: ${e.message}")
                // Bu xəta servis artıq bağlı deyilsə və ya heç bağlanmayıbsa baş verə bilər
            }
            isServiceBound = false
            // ViewModel-ə servisdən ayrıldığımızı bildirmək vacibdir
            viewModel.setOnlineAudioService(null)
        }
    }

    private fun setupBottomSheet() {
        Log.d(TAG, "setupBottomSheet çağırılır.")
        // _expandedPlayerBinding null ola biləcəyi üçün bottomSheetOnlineExpandedPlayer birbaşa binding-dən alınır
        bottomSheetBehavior = BottomSheetBehavior.from(binding.bottomSheetOnlineExpandedPlayer)
        bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN
        // Mini pleyer həmişə mövcud olacaq (ya da heç olmayacaq), ona görə peekHeight-i sıfır saxlayaq.
        // Əgər bir peekHeight istəyirsinizsə, mini pleyerin hündürlüyünə bərabər edə bilərsiniz.
        bottomSheetBehavior.peekHeight = 0 // Mini pleyerimiz ayrıca olduğu üçün bunu 0 saxlayırıq
        bottomSheetBehavior.isHideable = true // İstifadəçi sürüşdürərək tamamilə gizlədə bilsin

        bottomSheetBehavior.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(bottomSheet: View, newState: Int) {
                Log.d(TAG, "BottomSheet State Changed: ${stateToString(newState)}")
                when (newState) {
                    BottomSheetBehavior.STATE_EXPANDED,
                    BottomSheetBehavior.STATE_HALF_EXPANDED -> { // Yarım açıq vəziyyətini də nəzərə alaq (əgər istifadə olunursa)
                        miniPlayerBinding?.root?.visibility = View.GONE
                        expandedPlayerBinding?.buttonOnlinePlayerCollapse?.visibility = View.VISIBLE
                    }
                    BottomSheetBehavior.STATE_COLLAPSED -> { // Əgər peekHeight > 0 olsaydı bu vəziyyətə düşərdi
                        // Bizim halda peekHeight = 0 olduğu üçün bu vəziyyətə normalda düşməməlidir.
                        // Amma əgər düşərsə, mini pleyer göstərilməlidir (əgər audio varsa).
                        if (viewModel.currentlyPlayingOnlineItem.value != null) {
                            miniPlayerBinding?.root?.visibility = View.VISIBLE
                        } else {
                            miniPlayerBinding?.root?.visibility = View.GONE
                        }
                        expandedPlayerBinding?.buttonOnlinePlayerCollapse?.visibility = View.GONE
                    }
                    BottomSheetBehavior.STATE_HIDDEN -> {
                        // Gizli olduqda, əgər audio varsa mini pleyer görünməlidir
                        if (viewModel.currentlyPlayingOnlineItem.value != null) {
                            miniPlayerBinding?.root?.visibility = View.VISIBLE
                        } else {
                            miniPlayerBinding?.root?.visibility = View.GONE
                        }
                        expandedPlayerBinding?.buttonOnlinePlayerCollapse?.visibility = View.GONE
                    }
                    BottomSheetBehavior.STATE_DRAGGING -> {
                        // Sürüşdürmə zamanı mini pleyeri gizlətmək yaxşı fikirdir,
                        // çünki ya genişlənmiş pleyerə keçir, ya da gizlənir.
                        if (miniPlayerBinding?.root?.visibility == View.VISIBLE) {
                            miniPlayerBinding?.root?.visibility = View.GONE
                        }
                    }
                    BottomSheetBehavior.STATE_SETTLING -> {
                        // Heç nə etməyə ehtiyac yoxdur, son vəziyyət onStateChanged-də idarə olunacaq
                    }
                }
            }

            override fun onSlide(bottomSheet: View, slideOffset: Float) {
                // slideOffset: -1 (HIDDEN) ilə 1 (EXPANDED) arasında dəyişir.
                // 0 COLLAPSED/PEEK vəziyyətidir.
                // Mini pleyerin alfa-sını və ya görünürlüyünü idarə etmək üçün istifadə edilə bilər,
                // amma onStateChanged daha etibarlı ola bilər.
                // Məsələn, sürüşmə zamanı mini pleyeri gizlətmək:
                // if (slideOffset > -1.0f && slideOffset < 1.0f && bottomSheetBehavior.state == BottomSheetBehavior.STATE_DRAGGING) {
                //     miniPlayerBinding?.root?.visibility = View.GONE
                // }
                // Bu artıq onStateChanged-də DRAGGING vəziyyətində idarə olunur.
            }
        })
    }

    private fun setupPlayerClickListeners() {
        Log.d(TAG, "setupPlayerClickListeners çağırılır.")
        // Mini Pleyer Kontrolları
        miniPlayerBinding?.let { miniBinding ->
            miniBinding.buttonOnlinePlayerExpand.setOnClickListener {
                Log.d(TAG, "Mini player expand button clicked.")
                bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
            miniBinding.buttonOnlinePlayerPlayPauseMini.setOnClickListener {
                Log.d(TAG, "Mini player Play/Pause clicked.")
                viewModel.togglePlayPauseOnlinePlayer()
            }
            miniBinding.buttonOnlinePlayerRewindMini.setOnClickListener {
                Log.d(TAG, "Mini player Rewind 10s clicked.")
                viewModel.rewindOnlinePlayer(10000) // 10 saniyə
            }
            miniBinding.buttonOnlinePlayerForwardMini.setOnClickListener {
                Log.d(TAG, "Mini player Forward 10s clicked.")
                viewModel.forwardOnlinePlayer(10000) // 10 saniyə
            }
        }

        // Genişlənmiş Pleyer Kontrolları
        expandedPlayerBinding?.let { expandedBinding ->
            expandedBinding.buttonOnlinePlayerCollapse.setOnClickListener {
                Log.d(TAG, "Expanded player collapse button clicked.")
                bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN // Və ya STATE_COLLAPSED (əgər peekHeight varsa)
            }
            expandedBinding.buttonOnlinePlayerPlayPauseExpanded.setOnClickListener {
                Log.d(TAG, "Expanded player Play/Pause clicked.")
                viewModel.togglePlayPauseOnlinePlayer()
            }
            expandedBinding.buttonOnlinePlayerRewindExpanded.setOnClickListener {
                Log.d(TAG, "Expanded player Rewind 10s clicked.")
                viewModel.rewindOnlinePlayer(10000)
            }
            expandedBinding.buttonOnlinePlayerForwardExpanded.setOnClickListener {
                Log.d(TAG, "Expanded player Forward 10s clicked.")
                viewModel.forwardOnlinePlayer(10000)
            }
            expandedBinding.buttonOnlinePlayerShareExpanded.setOnClickListener {
                Log.d(TAG, "Expanded player Share clicked.")
                viewModel.currentlyPlayingOnlineItem.value?.let { item -> shareOnlineItem(item) }
            }
            expandedBinding.buttonOnlinePlayerOpenInBrowserExpanded.setOnClickListener {
                Log.d(TAG, "Expanded player Open in Browser clicked.")
                viewModel.currentlyPlayingOnlineItem.value?.let { item -> openUrl(item.foreignLandingUrl) }
            }

            expandedBinding.seekBarOnlinePlayerExpanded.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                var userProgress = 0
                var isUserSeeking = false // İstifadəçinin seekbar-ı əl ilə dəyişdirdiyini izləmək üçün
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        userProgress = progress
                        // Mövqeyi dərhal yeniləmək üçün (istifadəçi sürükləyərkən)
                        expandedBinding.textViewOnlinePlayerCurrentTimeExpanded.text = formatDuration(progress.toLong())
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = true
                    viewModel.pauseOnlinePlayerUpdate() // ViewModel-ə xəbər ver ki, mövqe yeniləməsini dayandırsın (əgər belə bir funksiya varsa)
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    viewModel.seekOnlinePlayer(userProgress.toLong())
                    viewModel.resumeOnlinePlayerUpdate() // ViewModel-ə xəbər ver ki, mövqe yeniləməsini davam etdirsin
                    isUserSeeking = false
                }
            })
        }
    }

    private fun setupRecyclerView() {
        Log.d(TAG, "setupRecyclerView çağırılır.")
        podcastAdapter = PodcastAdapter { podcast ->
            handlePodcastItemClick(podcast)
        }

        binding.recyclerViewPodcasts.apply {
            adapter = podcastAdapter
            // LayoutManager-i burada təyin etmək daha yaxşıdır.
            // Məsələn, GridLayoutManager və ya LinearLayoutManager
            layoutManager = GridLayoutManager(requireContext(), 2) // Nümunə olaraq 2 sütunlu Grid
            // ItemDecoration əlavə etmək olar (məsələn, boşluqlar üçün)
            // addItemDecoration(...)

            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    // Pagination üçün yoxlama
                    val layoutManager = recyclerView.layoutManager as GridLayoutManager
                    val totalItemCount = layoutManager.itemCount
                    val lastVisibleItemPosition = layoutManager.findLastVisibleItemPosition()
                    val visibleThreshold = 2 * layoutManager.spanCount // Son 2 sətrə çatanda yüklə

                    if (!viewModel.isLoadingMore.value &&
                        viewModel.canLoadMore.value &&
                        lastVisibleItemPosition + visibleThreshold >= totalItemCount &&
                        totalItemCount > 0 // Siyahı boş deyilsə
                    ) {
                        Log.d(TAG, "RecyclerView: Siyahının sonuna yaxınlaşıldı, daha çox podcast yüklənir.")
                        viewModel.loadMorePodcasts()
                    }
                }
            })
        }
    }
// PodcastsFragment.kt-nin ikinci hissəsi (birinci hissədən davam edir)
// ... class PodcastsFragment içində davam edir ...

    private fun handlePodcastItemClick(podcast: AudioResult) {
        Log.d(TAG, "Podcast klikləndi: '${podcast.title}'")
        // ViewModel-ə xəbər ver ki, bu elementi oxutmaq lazımdır.
        // ViewModel özü _playbackCommandRequest axınına emit edəcək.
        viewModel.playOnlineItem(podcast)

        // Bottom sheet-i dərhal genişləndirmək istəyirsinizsə, burada edə bilərsiniz:
        // bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
        // Amma UI yeniləmələri adətən observeViewModelStates-də idarə olunur.
    }

    private fun setupSwipeRefresh() {
        Log.d(TAG, "setupSwipeRefresh çağırılır.")
        binding.swipeRefreshLayoutPodcasts.setOnRefreshListener {
            Log.d(TAG, "SwipeRefresh: Siyahı yenilənir... Sorğu: '${viewModel.currentSearchQuery.value}'")
            // Hazırkı filter və sorğu ilə ilkin axtarışı yenidən başlat
            viewModel.searchInitialPodcasts(viewModel.currentSearchQuery.value)
            // Refreshing indikatorunu gizlətmək üçün viewModel.podcastsState-i dinləmək daha yaxşıdır,
            // çünki sorğu bitdikdən sonra gizlənməlidir.
            // binding.swipeRefreshLayoutPodcasts.isRefreshing = false // Bunu burada etməyin
        }
    }

    // *** observeViewModelStates METODUNDA DƏYİŞİKLİK OLACAQ ***
    private fun observeViewModelStates() {
        Log.d(TAG, "observeViewModelStates çağırılır.")
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {

                // --- YENİ BLOK: ViewModel-dən gələn playback komandasını dinləmək üçün ---
                launch {
                    viewModel.playbackCommandRequest.collectLatest { audioResult ->
                        Log.d(TAG, "Fragment: Playback command request received for: ${audioResult.title}")
                        audioResult.audioUrl?.let { url ->
                            val serviceIntent = Intent(requireContext(), OnlineAudioService::class.java).apply {
                                action = OnlineAudioService.ACTION_START_PLAYBACK
                                putExtra(OnlineAudioService.EXTRA_AUDIO_URL, url)
                                putExtra(OnlineAudioService.EXTRA_MEDIA_ID, audioResult.id)
                                putExtra(OnlineAudioService.EXTRA_TITLE, audioResult.title)
                                putExtra(OnlineAudioService.EXTRA_ARTIST, audioResult.creator)
                                putExtra(OnlineAudioService.EXTRA_THUMBNAIL_URL, audioResult.thumbnailUrl)
                            }
                            // Android O (API 26) və yuxarısı üçün startForegroundService, daha aşağı versiyalar üçün startService
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                requireContext().startForegroundService(serviceIntent)
                            } else {
                                requireContext().startService(serviceIntent)
                            }
                            Log.d(TAG, "OnlineAudioService started with ACTION_START_PLAYBACK for ${audioResult.title}")
                            // Bottom sheet-i burada da genişləndirmək olar, əgər istifadəçi klikləyəndə dərhal açılmasını istəyirsinizsə
                            // bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
                        } ?: Log.e(TAG, "Audio URL is null for ${audioResult.title}, cannot send start command to service.")
                    }
                }
                // --- YENİ BLOKUN SONU ---

                launch {
                    viewModel.podcastsState.collect { result ->
                        Log.d(TAG, "ViewModel Observer (podcastsState): Yeni vəziyyət - $result")
                        // SwipeRefreshLayout-un isRefreshing vəziyyətini idarə et
                        // Yalnız ResultWrapper.Loading olduqda və əgər swipeRefreshLayout hələ də isRefreshing=true deyilsə, true et.
                        // Nəticə gəldikdə (Success və ya Error) false et.
                        val isLoadingInitial = result is ResultWrapper.Loading && !viewModel.isLoadingMore.value
                        binding.swipeRefreshLayoutPodcasts.isRefreshing = isLoadingInitial && binding.swipeRefreshLayoutPodcasts.isRefreshing

                        // ProgressBar-ın görünürlüyü
                        // ProgressBar yalnız ilkin yükləmədə və swipeRefresh aktiv deyilsə göstərilməlidir.
                        // Və ya daha çox yükləmə (pagination) zamanı da göstərilə bilər (fərqli bir ProgressBar ilə).
                        binding.progressBarPodcasts.isVisible = result is ResultWrapper.Loading && !binding.swipeRefreshLayoutPodcasts.isRefreshing && podcastAdapter.itemCount == 0


                        when (result) {
                            is ResultWrapper.Success -> {
                                binding.swipeRefreshLayoutPodcasts.isRefreshing = false // Yükləmə bitdi
                                binding.textViewMessagePodcasts.isVisible = result.value.isEmpty()
                                if (result.value.isEmpty() && !viewModel.currentSearchQuery.value.isNullOrEmpty() && viewModel.currentSearchQuery.value != "all") {
                                    binding.textViewMessagePodcasts.text = getString(R.string.message_no_podcasts_found_for_query, viewModel.currentSearchQuery.value)
                                } else if (result.value.isEmpty()) {
                                    binding.textViewMessagePodcasts.text = getString(R.string.message_no_podcasts_found)
                                }
                                binding.recyclerViewPodcasts.isVisible = result.value.isNotEmpty()
                                podcastAdapter.submitList(result.value) // DiffUtil ilə siyahını yenilə
                            }
                            is ResultWrapper.Error -> {
                                binding.swipeRefreshLayoutPodcasts.isRefreshing = false // Yükləmə bitdi (xəta ilə)
                                binding.recyclerViewPodcasts.isVisible = false // Xəta varsa siyahını gizlət
                                binding.textViewMessagePodcasts.isVisible = true
                                binding.textViewMessagePodcasts.text = result.message ?: getString(R.string.message_unknown_error)
                            }
                            is ResultWrapper.Loading -> {
                                // Bu vəziyyət yuxarıda progressBarPodcasts.isVisible ilə idarə olunur
                                // Əgər siyahı boş deyilsə və yeni məlumat yüklənirsə (məs. filter dəyişib),
                                // RecyclerView-i gizlətməyə ehtiyac yoxdur.
                                if (podcastAdapter.itemCount == 0) { // Yalnız siyahı tamamilə boşdursa mesajı gizlət
                                    binding.textViewMessagePodcasts.isVisible = false
                                }
                            }
                        }
                    }
                }

                launch {
                    viewModel.availableSources.collect { sources ->
                        updateSourceFilterChips(sources, viewModel.selectedSourceFilter.value)
                    }
                }

                launch {
                    viewModel.currentlyPlayingOnlineItem.collect { playingItem ->
                        updatePlayerUi(playingItem) // Pleyer UI-ını yenilə
                        val isPlaying = viewModel.isOnlinePlayerPlaying.value
                        podcastAdapter.updatePlaybackState(playingItem?.id, isPlaying)
                        if (playingItem != null) {
                            // Əgər bir şey səsləndirilirsə və bottom sheet bağlıdırsa/gizlidirsə, mini pleyeri göstər
                            if (bottomSheetBehavior.state == BottomSheetBehavior.STATE_HIDDEN ||
                                bottomSheetBehavior.state == BottomSheetBehavior.STATE_COLLAPSED) { // COLLAPSED-ı da yoxla
                                miniPlayerBinding?.root?.visibility = View.VISIBLE
                            } else { // Əgər bottom sheet açıqdırsa (EXPANDED, HALF_EXPANDED, DRAGGING, SETTLING)
                                miniPlayerBinding?.root?.visibility = View.GONE
                            }
                            // Mahnı dəyişdikdə və ya ilk dəfə başlayanda bottom sheet-i avtomatik açmaq istəyirsinizsə:
                            // if (bottomSheetBehavior.state == BottomSheetBehavior.STATE_HIDDEN) {
                            //    bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED // Və ya COLLAPSED (əgər mini pleyer peekHeight-dirsə)
                            // }
                        } else { // Heç nə səsləndirilmirsə
                            miniPlayerBinding?.root?.visibility = View.GONE
                            // Əgər heç nə oxunmursa və bottom sheet açıqdırsa, onu gizlət
                            if (bottomSheetBehavior.state != BottomSheetBehavior.STATE_HIDDEN) {
                                bottomSheetBehavior.state = BottomSheetBehavior.STATE_HIDDEN
                            }
                        }
                    }
                }

                launch {
                    viewModel.isOnlinePlayerPlaying.collect { isPlaying ->
                        val currentItemId = viewModel.currentlyPlayingOnlineItem.value?.id
                        podcastAdapter.updatePlaybackState(currentItemId, isPlaying)
                        Log.d(TAG, "ViewModel Observer (isOnlinePlayerPlaying): $isPlaying")
                        val playPauseIcon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_circle_filled // Düzgün ikonları seçin
                        miniPlayerBinding?.buttonOnlinePlayerPlayPauseMini?.setImageResource(playPauseIcon)
                        expandedPlayerBinding?.buttonOnlinePlayerPlayPauseExpanded?.setImageResource(playPauseIcon)
                    }
                }

                launch {
                    viewModel.onlinePlayerPosition.collect { position ->
                        // Yalnız istifadəçi seekbar-a toxunmursa (isPressed == false) və ya
                        // isUserSeeking (setOnSeekBarChangeListener-də təyin etdiyimiz flag) false-dursa yenilə
                        expandedPlayerBinding?.let {
                            if (!it.seekBarOnlinePlayerExpanded.isPressed) {
                                it.seekBarOnlinePlayerExpanded.progress = position.toInt()
                                it.textViewOnlinePlayerCurrentTimeExpanded.text = formatDuration(position)
                            }
                        }
                    }
                }
                launch {
                    viewModel.onlinePlayerDuration.collect { duration ->
                        expandedPlayerBinding?.seekBarOnlinePlayerExpanded?.max = duration.toInt()
                        expandedPlayerBinding?.textViewOnlinePlayerTotalTimeExpanded?.text = formatDuration(duration)
                    }
                }
            }
        }
    }

    private fun updatePlayerUi(item: AudioResult?) {
        miniPlayerBinding?.let { miniBinding ->
            expandedPlayerBinding?.let { expandedBinding ->
                if (item != null) {
                    miniBinding.textViewOnlinePlayerTitleMini.text = item.title ?: getString(R.string.unknown_title)
                    miniBinding.textViewOnlinePlayerCreatorMini.text = item.creator ?: getString(R.string.unknown_artist)
                    // Mini pleyer üçün arxa fon şəkli (blur effekti ilə)
                    miniBinding.imageViewOnlinePlayerBgBlur.load(item.thumbnailUrl) {
                        placeholder(R.drawable.ic_default_album_art_blurred) // Yer tutucu şəkil
                        error(R.drawable.ic_default_album_art_blurred) // Xəta baş verdikdə göstəriləcək şəkil
                        crossfade(true) // Crossfade animasiyası
                        // transformations(BlurTransformation(requireContext(), 15f, 2f)) // Blur effekti (əgər istifadə edirsinizsə)
                    }

                    expandedBinding.textViewOnlinePlayerTitleExpanded.text = item.title ?: getString(R.string.unknown_title)
                    expandedBinding.textViewOnlinePlayerCreatorExpanded.text = item.creator ?: getString(R.string.unknown_artist)
                    // Genişlənmiş pleyer üçün əsas şəkil (əgər varsa)
                    // expandedBinding.imageViewOnlinePlayerArtworkExpanded.load(item.thumbnailUrl) { ... }
                } else {
                    // Heç nə oxunmursa, pleyer UI-ını təmizlə
                    miniBinding.textViewOnlinePlayerTitleMini.text = ""
                    miniBinding.textViewOnlinePlayerCreatorMini.text = ""
                    miniBinding.imageViewOnlinePlayerBgBlur.setImageResource(R.drawable.ic_default_album_art_blurred) // Defolt şəkil

                    expandedBinding.textViewOnlinePlayerTitleExpanded.text = ""
                    expandedBinding.textViewOnlinePlayerCreatorExpanded.text = ""
                    expandedBinding.seekBarOnlinePlayerExpanded.progress = 0
                    expandedBinding.textViewOnlinePlayerCurrentTimeExpanded.text = formatDuration(0)
                    expandedBinding.textViewOnlinePlayerTotalTimeExpanded.text = formatDuration(0)
                }
            }
        }
    }


    private fun updateSourceFilterChips(sources: List<String>, selectedSource: String?) {
        binding.chipGroupSourceFilters.removeAllViews() // Əvvəlki çipləri təmizlə
        sources.forEach { sourceName ->
            // Chip-i proqramatik olaraq yaratmaq və ya layout-dan inflate etmək olar
            val chip = LayoutInflater.from(requireContext()).inflate(R.layout.item_chip_filter, binding.chipGroupSourceFilters, false) as Chip
            chip.text = if (sourceName == "all") getString(R.string.filter_all_sources) else sourceName.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            chip.isCheckable = true
            chip.isChecked = sourceName == (selectedSource ?: "all") // Əgər selectedSource null-dırsa, "all" seçilsin
            chip.id = View.generateViewId() // Hər çip üçün unikal ID
            chip.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) {
                    Log.d(TAG, "Çip seçildi: $sourceName")
                    viewModel.setSelectedSourceFilter(sourceName)
                }
            }
            binding.chipGroupSourceFilters.addView(chip)
        }
    }

    private fun shareOnlineItem(item: AudioResult) {
        val shareText = "${item.title ?: getString(R.string.unknown_title)} - ${item.creator ?: getString(R.string.unknown_artist)}\n${item.foreignLandingUrl ?: item.audioUrl ?: ""}"
        val sendIntent: Intent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            type = "text/plain"
        }
        try {
            val shareIntent = Intent.createChooser(sendIntent, getString(R.string.share_audio_title)) // Başlıq əlavə etmək olar
            startActivity(shareIntent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.error_no_app_for_sharing, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openUrl(url: String?) {
        if (url.isNullOrEmpty()) {
            Toast.makeText(context, R.string.error_url_not_found, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.error_no_app_to_open_link, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Log.e(TAG, "Link açılarkən xəta: $url", e)
            Toast.makeText(context, R.string.error_opening_link, Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatDuration(millis: Long): String {
        val minutes = TimeUnit.MILLISECONDS.toMinutes(millis)
        val seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60 // Qalan saniyələr
        return String.format("%02d:%02d", minutes, seconds)
    }

    private fun stateToString(state: Int): String {
        return when (state) {
            BottomSheetBehavior.STATE_COLLAPSED -> "COLLAPSED"
            BottomSheetBehavior.STATE_DRAGGING -> "DRAGGING"
            BottomSheetBehavior.STATE_EXPANDED -> "EXPANDED"
            BottomSheetBehavior.STATE_HALF_EXPANDED -> "HALF_EXPANDED"
            BottomSheetBehavior.STATE_HIDDEN -> "HIDDEN"
            BottomSheetBehavior.STATE_SETTLING -> "SETTLING"
            else -> "UNKNOWN_STATE ($state)"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Log.d(TAG, "onDestroyView çağırıldı. Binding null edilir.")
        // RecyclerView adapterini null etmək sızmaların qarşısını almağa kömək edə bilər
        binding.recyclerViewPodcasts.adapter = null
        _expandedPlayerBinding = null // Mütləq null etmək lazımdır
        _miniPlayerBinding = null // Mütləq null etmək lazımdır
        _binding = null // Əsas binding-i də null et
    }
}