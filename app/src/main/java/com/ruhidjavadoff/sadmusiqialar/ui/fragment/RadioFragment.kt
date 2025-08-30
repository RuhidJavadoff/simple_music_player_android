// File: com/ruhidjavadoff/sadmusiqialar/ui/fragment/RadioFragment.kt
package com.ruhidjavadoff.sadmusiqialar.ui.fragment

// import android.content.ComponentName // ARTIQ LAZIM DEYİL
import android.content.Context
import android.content.Intent
// import android.content.ServiceConnection // ARTIQ LAZIM DEYİL
import android.os.Build // Build.VERSION.SDK_INT üçün
import android.os.Bundle
// import android.os.IBinder // ARTIQ LAZIM DEYİL
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat // ContextCompat.startForegroundService üçün
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import coil.load
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.adapter.RadioAdapter
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentRadioBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.LayoutRadioMiniPlayerBinding
import com.ruhidjavadoff.sadmusiqialar.service.RadioService // MediaSessionService olan RadioService-imiz
import com.ruhidjavadoff.sadmusiqialar.ui.model.RadioStation // ui.model.RadioStation
import com.ruhidjavadoff.sadmusiqialar.viewmodel.RadioUiState
import com.ruhidjavadoff.sadmusiqialar.viewmodel.RadioViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class RadioFragment : Fragment() {

    private var _binding: FragmentRadioBinding? = null
    private val binding get() = _binding!!

    private var _miniPlayerBinding: LayoutRadioMiniPlayerBinding? = null
    private val miniPlayerBinding get() = _miniPlayerBinding

    private val TAG = "RadioFragment_MediaCtrl" // TAG-ı yenilədim

    private val viewModel: RadioViewModel by viewModels()
    private lateinit var radioAdapter: RadioAdapter

    // --- ServiceConnection və onunla bağlı dəyişənlər SİLİNDİ ---
    // private var boundRadioService: RadioService? = null
    // private var isServiceBound = false
    // private val serviceConnection = object : ServiceConnection { ... }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRadioBinding.inflate(inflater, container, false)
        try {
            _miniPlayerBinding = LayoutRadioMiniPlayerBinding.bind(binding.includedRadioMiniPlayer.root)
            Log.d(TAG, "Mini player binding successful.")
        } catch (e: Exception) {
            Log.e(TAG, "Error binding mini player: ${e.message}")
        }
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated called")

        setupRecyclerView()
        setupClickListeners()
        observeViewModelState() // Bu metodda playbackCommandRequest dinləniləcək
        setupSwipeRefresh() // SwipeRefresh üçün ayrı metod çağıraq
    }

    // --- onStart və onStop metodlarından bind/unbind məntiqi SİLİNDİ ---
    // Servis indi Intent ilə başladılacaq və ViewModel MediaController ilə əlaqə quracaq.
    // ViewModel-in özü MediaController-in qoşulmasını idarə edir.
    override fun onStart() {
        super.onStart()
        // ViewModel MediaController-ə qoşulmağı özü idarə edir (məsələn, init blokunda)
        // Burada xüsusi bir şey etməyə ehtiyac yoxdur.
        Log.d(TAG, "onStart çağırıldı.")
    }

    override fun onStop() {
        super.onStop()
        // ViewModel MediaController-dən ayrılmağı özü idarə edir (məsələn, onCleared-da)
        Log.d(TAG, "onStop çağırıldı.")
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefreshLayoutRadioStations.setOnRefreshListener {
            Log.d(TAG, "SwipeRefresh: Radio stansiyaları yenilənir...")
            // viewModel.loadRadioStations() // Və ya xüsusi refresh metodu
            // Hazırda loadRadioStations init-də çağırılır. Yeniləmə üçün ayrıca funksiya daha yaxşıdır.
            // Nümunə olaraq:
            Toast.makeText(requireContext(), "Siyahı yeniləndi (nümunə)", Toast.LENGTH_SHORT).show()
            binding.swipeRefreshLayoutRadioStations.isRefreshing = false // ViewModel-dən idarə etmək daha yaxşıdır
        }
    }

    private fun setupRecyclerView() {
        radioAdapter = RadioAdapter(
            onItemClicked = { radioStation: RadioStation ->
                Log.d(TAG, "Adapter item clicked: ${radioStation.name}")
                viewModel.playRadioStation(radioStation) // ViewModel-ə əmr göndərir
            },
            onPlayButtonClicked = { radioStation: RadioStation ->
                Log.d(TAG, "Adapter play button clicked: ${radioStation.name}")
                viewModel.playRadioStation(radioStation) // ViewModel-ə əmr göndərir
            }
        )
        binding.recyclerViewRadioStations.apply {
            adapter = radioAdapter
            layoutManager = GridLayoutManager(requireContext(), 2)
        }
    }

    private fun setupClickListeners() {
        miniPlayerBinding?.buttonRadioMiniPlayPause?.setOnClickListener {
            viewModel.togglePlayPause() // ViewModel MediaController vasitəsilə idarə edəcək
        }
        miniPlayerBinding?.root?.setOnClickListener {
            Toast.makeText(requireContext(), "Mini Player-ə klikləndi", Toast.LENGTH_SHORT).show()
            // TODO: Mini pleyerə kliklədikdə tam ekran pleyerə keçid
        }
    }

    // File: com/ruhidjavadoff/sadmusiqialar/ui/fragment/RadioFragment.kt

// ... (digər importlar və klassın yuxarı hissəsi olduğu kimi qalır) ...

    private fun observeViewModelState() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {

                // ViewModel-dən gələn UI vəziyyətini izlə
                launch {
                    viewModel.uiState.collectLatest { state ->
                        Log.d(TAG, "UI State: isPlaying=${state.isPlaying}, station=${state.currentlyPlayingStation?.name}, isLoading=${state.isLoading}")
                        radioAdapter.submitList(state.stations)

                        // YENİ ƏLAVƏ EDİLMİŞ SƏTİR: Adapterə ifa vəziyyətini bildir
                        radioAdapter.updatePlaybackState(state.currentlyPlayingStation?.id, state.isPlaying)

                        binding.textViewMessageRadioStations.isVisible = state.stations.isEmpty() && !state.isLoading
                        // ProgressBar-ı yalnız ilkin yükləmədə və ya stansiya dəyişərkən göstər
                        binding.progressBarRadioStations.isVisible = state.isLoading && state.stations.isEmpty()


                        if (binding.swipeRefreshLayoutRadioStations.isRefreshing && !state.isLoading) {
                            binding.swipeRefreshLayoutRadioStations.isRefreshing = false
                        }
                        updateMiniPlayer(state)

                        state.errorMessage?.let { message ->
                            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                            viewModel.clearErrorMessage()
                        }
                    }
                }

                // ViewModel-dən gələn ifa əmrini izlə və servisi başlat
                launch {
                    viewModel.playbackCommandRequest.collectLatest { stationToPlay ->
                        Log.d(TAG, "Fragment: Playback command request received for: ${stationToPlay.name}")
                        if (stationToPlay.streamUrl.isNotEmpty()) {
                            val serviceIntent = Intent(requireContext(), RadioService::class.java).apply {
                                action = RadioService.ACTION_PLAY_RADIO_STREAM
                                putExtra(RadioService.EXTRA_RADIO_ID, stationToPlay.id)
                                putExtra(RadioService.EXTRA_RADIO_NAME, stationToPlay.name)
                                putExtra(RadioService.EXTRA_STREAM_URL, stationToPlay.streamUrl)
                                // RadioStation modelinizdə thumbnailUrl var, RadioService isə EXTRA_ARTWORK_URL gözləyir
                                putExtra(RadioService.EXTRA_ARTWORK_URL, stationToPlay.thumbnailUrl)
                                // Əgər RadioStation modelinizdə broadcaster və genre varsa və RadioService onları gözləyirsə:
                                // putExtra(RadioService.EXTRA_RADIO_BROADCASTER, stationToPlay.broadcaster)
                                // putExtra(RadioService.EXTRA_GENRE, stationToPlay.genre)
                            }
                            try {
                                Log.d(TAG, "Starting RadioService with ACTION_PLAY_RADIO_STREAM for ${stationToPlay.name}")
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    ContextCompat.startForegroundService(requireContext(), serviceIntent)
                                } else {
                                    requireContext().startService(serviceIntent)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Error starting RadioService: ${e.message}", e)
                                Toast.makeText(requireContext(), "Radio xidmətini başlatmaq mümkün olmadı.", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Log.e(TAG, "Stream URL boşdur (${stationToPlay.name}), servis başladılmır.")
                            Toast.makeText(requireContext(), "Radio axını URL-i tapılmadı.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

// ... (qalan Fragment kodu olduğu kimi qalır) ...


    private fun updateMiniPlayer(state: RadioUiState) {
        miniPlayerBinding?.let { playerBinding ->
            val currentStation = state.currentlyPlayingStation
            if (currentStation != null) {
                playerBinding.textViewRadioMiniName.text = currentStation.name
                if (!currentStation.thumbnailUrl.isNullOrEmpty()) {
                    playerBinding.imageViewRadioMiniArtwork.load(currentStation.thumbnailUrl) {
                        placeholder(R.drawable.ic_default_album_art_widget)
                        error(R.drawable.ic_default_album_art_widget)
                        crossfade(true)
                    }
                } else {
                    playerBinding.imageViewRadioMiniArtwork.setImageResource(R.drawable.ic_default_album_art_widget)
                }
            } else {
                playerBinding.textViewRadioMiniName.text = getString(R.string.radio_mini_player_default_title)
                playerBinding.imageViewRadioMiniArtwork.setImageResource(R.drawable.ic_default_album_art_widget) // ic_default_radio_art daha uyğun ola bilər
            }

            // Yüklənmə vəziyyətini göstər (əgər ProgressBar varsa)
            // playerBinding.progressBarMiniPlayer.isVisible = state.isLoading && currentStation != null

            playerBinding.buttonRadioMiniPlayPause.setImageResource(
                if (state.isPlaying && currentStation != null) R.drawable.ic_pause else R.drawable.ic_play
            )
            Log.d(TAG, "Mini player UI updated. Current: ${currentStation?.name}, isPlaying: ${state.isPlaying}, isLoading: ${state.isLoading}")

        } ?: Log.w(TAG, "MiniPlayerBinding is null, cannot update mini player UI.")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::radioAdapter.isInitialized) {
            binding.recyclerViewRadioStations.adapter = null
        }
        _miniPlayerBinding = null
        _binding = null
        Log.d(TAG, "onDestroyView: Bindings cleared.")
    }
}