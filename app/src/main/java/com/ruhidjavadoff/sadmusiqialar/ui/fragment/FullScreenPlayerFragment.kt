package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.annotation.SuppressLint // OnTouchListener üçün əlavə edildi
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.GestureDetector // Jest üçün əlavə edildi
import android.view.LayoutInflater
import android.view.MotionEvent // Jest üçün əlavə edildi
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.annotation.AttrRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.GestureDetectorCompat // Jest üçün əlavə edildi
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentFullScreenPlayerBinding
import com.ruhidjavadoff.sadmusiqialar.ui.activity.SettingsActivity
import com.ruhidjavadoff.sadmusiqialar.utils.PlaybackManager
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale // Speed text üçün
import java.util.concurrent.TimeUnit
import kotlin.math.abs // Swipe üçün əlavə edildi

// RepeatMode enumunu import edirik (əgər lazımdırsa, yoxlayın)
// import com.ruhidjavadoff.sadmusiqialar.ui.fragment.RepeatMode

class FullScreenPlayerFragment : Fragment(), PlaybackSpeedListener {

    private val TAG = "FullScreenPlayerFrag"
    private var _binding: FragmentFullScreenPlayerBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels()
    private var playbackManager: PlaybackManager? = null

    private var currentTrack: Music? = null
    private var isSeeking: Boolean = false

    // --- Jest üçün Dəyişən ---
    private lateinit var gestureDetector: GestureDetectorCompat
    // --------------------------

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFullScreenPlayerBinding.inflate(inflater, container, false)
        Log.d(TAG, "onCreateView")
        return binding.root
    }

    @SuppressLint("ClickableViewAccessibility") // OnTouchListener üçün
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated")
        playbackManager = viewModel.playbackManager
        if (playbackManager == null) {
            Log.e(TAG, "PlaybackManager is null! Popping back stack.")
            activity?.supportFragmentManager?.popBackStack()
            return
        }
        Log.i(TAG, "PlaybackManager instance obtained: $playbackManager")


        // --- Jest Detektorunun Qurulması ---
        gestureDetector = GestureDetectorCompat(requireContext(), SwipeGestureListener())

        // Fragment-in kök görünüşünə toxunma dinləyicisini əlavə edirik
        binding.root.setOnTouchListener { _, event ->
            // Toxunma hadisəsini jest detektoruna ötürürük
            // gestureDetector.onTouchEvent həmişə çağırılmalıdır.
            val handled = gestureDetector.onTouchEvent(event)
            // Jest detektoru hadisəni emal etsə də (məs. onFling), bəzən toxunmanı
            // "istehlak etmək" (true qaytarmaq) lazımdır ki, arxadakı və ya altındakı
            // elementlər reaskiya verməsin. Eyni zamanda, SeekBar kimi elementlərin
            // işləməsi üçün bəzən false qaytarmaq lazım gəlir.
            // Ən sadə halda, jest detektorunun nəticəsinə baxmaq olar,
            // amma daha etibarlı olmaq üçün həmişə true qaytarıb, jest listener
            // içində popBackStack etmək kifayətdir. Əgər bu, SeekBar ilə problem
            // yaradarsa, onTouchListener-i binding.root yerinə, məsələn,
            // albom şəkli (binding.imgAlbumArtFull) kimi daha spesifik bir
            // görünüşə tətbiq etmək olar.
            handled // Jest detektorunun nəticəsini qaytarırıq (əgər true isə, hadisə emal edilib)
            // Alternativ: return true // Həmişə istehlak et (SeekBar-ı yoxla)
        }
        // -----------------------------------

        setupClickListeners()
        setupSeekBarListener()
        observeViewModelAndPlayback()

        binding.txtTrackTitleFull.isSelected = true
        binding.txtAlbumArtistFull.isSelected = true
    }

    // --- Swipe Jest Listener ---
    private inner class SwipeGestureListener : GestureDetector.SimpleOnGestureListener() {

        // Bu dəyərləri cihazın ekran ölçüsünə və istəyinizə görə tənzimləyin
        private val SWIPE_THRESHOLD_DISTANCE = 100 // Minimum sürüşdürmə məsafəsi (pixel)
        private val SWIPE_THRESHOLD_VELOCITY = 100 // Minimum sürüşdürmə sürəti (pixel/saniyə)

        // onDown metodu true qaytarmalıdır ki, digər jestlər (onFling kimi) işləsin
        override fun onDown(e: MotionEvent): Boolean {
            // Log.d(TAG, "GestureListener: onDown") // Diaqnostika üçün
            return true // Vacibdir!
        }

        // Scroll jestlərini də tuta bilər (əgər lazım olarsa)
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            // Log.d(TAG, "GestureListener: onScroll - distanceY: $distanceY") // Diaqnostika üçün
            // İstəsəniz, scroll jestinə də reaksiya verə bilərsiniz (məsələn, yarı bağlanma animasiyası)
            return super.onScroll(e1, e2, distanceX, distanceY)
        }


        override fun onFling(
            e1: MotionEvent?, // Başlanğıc nöqtəsi (null ola bilər)
            e2: MotionEvent,  // Bitiş nöqtəsi
            velocityX: Float, // Üfüqi sürət (pixel/saniyə)
            velocityY: Float  // Şaquli sürət (pixel/saniyə)
        ): Boolean {
            if (e1 == null) {
                Log.w(TAG, "onFling: MotionEvent e1 is null, cannot calculate swipe.")
                return false // Başlanğıc nöqtəsi yoxdursa, heç nə etmə
            }

            val diffY = e2.y - e1.y
            val diffX = e2.x - e1.x

            Log.d(TAG, "onFling: diffY=${diffY.toInt()}, diffX=${diffX.toInt()}, velocityY=${velocityY.toInt()}, velocityX=${velocityX.toInt()}")

            try {
                // Aşağıya doğru sürüşdürməni yoxlayırıq:
                // 1. Şaquli hərəkət üfüqidən daha dominant olsun (əyilmə bucağı > 45 dərəcə)
                // 2. Şaquli məsafə minimum həddi keçsin
                // 3. Şaquli sürət minimum həddi keçsin
                // 4. İstiqamət aşağıya doğru olsun (diffY > 0)
                if (abs(diffX) < abs(diffY) &&
                    abs(diffY) > SWIPE_THRESHOLD_DISTANCE &&
                    abs(velocityY) > SWIPE_THRESHOLD_VELOCITY &&
                    diffY > 0) {

                    Log.i(TAG, "Swipe down detected! Popping back stack.")
                    // Fraqmenti bağlamaq üçün back stack-i geri çəkirik
                    parentFragmentManager.popBackStack()
                    return true // Jest emal edildi
                } else {
                    Log.d(TAG, "onFling: Swipe did not meet criteria for dismissal.")
                }
            } catch (exception: Exception) {
                Log.e(TAG, "Error during onFling calculation", exception)
            }
            return false // Jest aşağıya doğru sürüşdürmə kimi qəbul edilmədi
        }
    }
    // ---------------------------


    private fun setupClickListeners() {
        Log.d(TAG, "setupClickListeners")
        binding.btnBack.setOnClickListener {
            activity?.supportFragmentManager?.popBackStack()
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }

        binding.btnActionShare.setOnClickListener {
            currentTrack?.let { shareTrack(it) }
                ?: Toast.makeText(requireContext(), "Paylaşmaq üçün mahnı yoxdur", Toast.LENGTH_SHORT).show()
        }

        binding.btnActionFavorite.setOnClickListener {
            currentTrack?.let { track ->
                val isCurrentlyFavorite = viewModel.isFavorite(track.id)
                viewModel.toggleFavoriteStatus(track.id, !isCurrentlyFavorite)
                updateFavoriteButton(!isCurrentlyFavorite)
            }
        }

        binding.btnActionSpeed.setOnClickListener {
            val currentSpeed = playbackManager?.getCurrentPlaybackSpeed() ?: 1.0f
            Log.i(TAG, "Speed button clicked. Current speed: $currentSpeed.")
            val sheet = PlaybackSpeedBottomSheetDialogFragment.newInstance(currentSpeed)
            sheet.show(childFragmentManager, PlaybackSpeedBottomSheetDialogFragment.TAG)
        }

        binding.btnActionSleepTimer.setOnClickListener {
            val sheet = SleepTimerBottomSheetDialogFragment()
            sheet.show(childFragmentManager, SleepTimerBottomSheetDialogFragment.TAG)
        }

        binding.btnActionDelete.setOnClickListener {
            currentTrack?.let { showDeleteConfirmationDialog(it) }
                ?: Toast.makeText(requireContext(), "Silmək üçün mahnı yoxdur", Toast.LENGTH_SHORT).show()
        }

        binding.btnPlayPauseFull.setOnClickListener {
            playbackManager?.let {
                if (it.isPlaying.value) it.pause() else it.play()
            }
        }

        binding.btnNextFull.setOnClickListener {
            playbackManager?.seekToNext()
        }

        binding.btnPreviousFull.setOnClickListener {
            playbackManager?.seekToPrevious()
        }

        binding.btnShuffleBottom.setOnClickListener {
            val currentMode = playbackManager?.shuffleModeEnabled?.value ?: false
            val newMode = !currentMode
            Log.d(TAG, "Shuffle button clicked. Setting new mode: $newMode")
            playbackManager?.setShuffleModeEnabled(newMode)
        }

        binding.btnRepeat.setOnClickListener {
            val currentMode = playbackManager?.repeatMode?.value ?: RepeatMode.OFF
            val nextMode = getNextRepeatMode(currentMode)
            Log.d(TAG, "Repeat button clicked. Setting new mode: $nextMode")
            playbackManager?.setRepeatMode(nextMode)
        }
    }

    private fun setupSeekBarListener() {
        binding.seekBarFull.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            var userProgress: Int = 0
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    userProgress = progress
                    binding.txtCurrentTime.text = formatDuration(progress.toLong())
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeeking = true
                Log.d(TAG, "SeekBar: Start tracking touch")
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isSeeking = false
                Log.d(TAG, "SeekBar: Stop tracking touch. Seeking to: $userProgress")
                playbackManager?.seekTo(userProgress.toLong())
            }
        })
    }

    private fun observeViewModelAndPlayback() {
        Log.d(TAG, "observeViewModelAndPlayback called")
        if (playbackManager == null) {
            Log.e(TAG, "Cannot observe PlaybackManager in observeViewModelAndPlayback, it's null!")
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                Log.d(TAG, "Lifecycle is STARTED, starting observers.")
                launch {
                    viewModel.miniPlayerTrack.collectLatest { track ->
                        Log.d(TAG, "Observed track change: ${track?.title}")
                        currentTrack = track
                        updateUiWithTrack(track)
                    }
                }
                launch {
                    playbackManager?.isPlaying?.collectLatest { isPlaying ->
                        Log.d(TAG, "Observed isPlaying change: $isPlaying")
                        updatePlayPauseButton(isPlaying)
                    }
                }
                launch {
                    playbackManager?.playbackPositionState?.collectLatest { (position, duration) ->
                        // Log.d(TAG, "Observed position/duration change: Pos=$position, Dur=$duration") // Çox log yaratmamaq üçün şərhdə
                        updateSeekBarAndTime(position, duration)
                    }
                }
                launch {
                    playbackManager?.shuffleModeEnabled?.collectLatest { shuffleEnabled ->
                        Log.d(TAG, "Observed shuffleModeEnabled change: $shuffleEnabled")
                        updateShuffleButton(shuffleEnabled)
                    }
                }
                launch {
                    playbackManager?.repeatMode?.collectLatest { repeatMode ->
                        Log.d(TAG, "Observed repeatMode change: $repeatMode")
                        updateRepeatButton(repeatMode)
                    }
                }
                launch {
                    Log.d(TAG, "Setting up playbackSpeed observer...")
                    playbackManager?.playbackSpeed?.collectLatest { speed ->
                        Log.i(TAG, "Observed playbackSpeed change from PlaybackManager: $speed")
                        updateSpeedButton(speed)
                    }
                }
            }
        }
    }

    private fun updateUiWithTrack(track: Music?) {
        currentTrack = track
        if (view == null) return // Fragment görünüşü məhv edilibsə, UI yeniləməsini dayandır

        if (track != null) {
            binding.txtTrackTitleFull.text = track.title
            binding.txtAlbumArtistFull.text = "${track.album} - ${track.artist}"
            // isSelected xüsusiyyətini sıfırlayıb yenidən təyin etmək mətnin hərəkətini yenidən başlada bilər
            binding.txtTrackTitleFull.isSelected = false
            binding.txtAlbumArtistFull.isSelected = false
            binding.txtTrackTitleFull.isSelected = true
            binding.txtAlbumArtistFull.isSelected = true

            // Glide istifadə edərkən context tələb edir, `this` fragmentə istinad edir
            if (isAdded && context != null) { // Fragmentin aktiv və kontekstə bağlı olduğunu yoxla
                Glide.with(this)
                    .load(track.albumArtUri ?: track.contentUri)
                    .placeholder(R.drawable.ic_playeralbom)
                    .error(R.drawable.ic_playeralbom)
                    .fallback(R.drawable.ic_playeralbom)
                    .into(binding.imgAlbumArtFull)
            } else {
                Log.w(TAG, "updateUiWithTrack: Fragment not added or context is null, cannot load image.")
                binding.imgAlbumArtFull.setImageResource(R.drawable.ic_playeralbom) // Default şəkil
            }


            updateFavoriteButton(viewModel.isFavorite(track.id))

        } else {
            binding.txtTrackTitleFull.text = ""
            binding.txtAlbumArtistFull.text = ""
            binding.imgAlbumArtFull.setImageResource(R.drawable.ic_playeralbom)
            binding.seekBarFull.max = 0
            binding.seekBarFull.progress = 0
            binding.txtCurrentTime.text = formatDuration(0)
            binding.txtTotalTime.text = formatDuration(0)
            updateFavoriteButton(false)
        }
    }

    private fun updatePlayPauseButton(isPlaying: Boolean) {
        if (view == null) return
        binding.btnPlayPauseFull.setImageResource(
            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )
    }

    private fun updateFavoriteButton(isFavorite: Boolean) {
        if (view == null) return
        binding.btnActionFavorite.setImageResource(
            if (isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_border
        )
        val tintColor = ContextCompat.getColor(requireContext(),
            if (isFavorite) R.color.favorite_icon_tint else R.color.default_icon_tint)
        binding.btnActionFavorite.imageTintList = ColorStateList.valueOf(tintColor)
    }

    private fun updateSeekBarAndTime(currentPosition: Long, duration: Long) {
        if (view == null) return
        if (duration <= 0) {
            binding.seekBarFull.max = 0
            binding.seekBarFull.progress = 0
            binding.txtCurrentTime.text = formatDuration(0)
            binding.txtTotalTime.text = formatDuration(0)
            binding.seekBarFull.isEnabled = false
            return
        }
        binding.seekBarFull.isEnabled = true
        binding.seekBarFull.max = duration.toInt()
        binding.txtTotalTime.text = formatDuration(duration)
        if (!isSeeking) {
            binding.seekBarFull.progress = currentPosition.toInt()
            binding.txtCurrentTime.text = formatDuration(currentPosition)
        }
    }

    private fun updateRepeatButton(mode: RepeatMode) {
        if (view == null) return
        val iconRes: Int
        val contentDescRes: Int
        @AttrRes val tintAttr: Int

        when (mode) {
            RepeatMode.OFF -> {
                iconRes = R.drawable.ic_repeat
                contentDescRes = R.string.action_repeat_off
                tintAttr = com.google.android.material.R.attr.colorOnSurfaceVariant
            }
            RepeatMode.ALL -> {
                iconRes = R.drawable.ic_repeat
                contentDescRes = R.string.action_repeat_all
                tintAttr = com.google.android.material.R.attr.colorPrimary
            }
            RepeatMode.ONE -> {
                iconRes = R.drawable.ic_repeat_one
                contentDescRes = R.string.action_repeat_one
                tintAttr = com.google.android.material.R.attr.colorPrimary
            }
        }
        binding.btnRepeat.setImageResource(iconRes)
        binding.btnRepeat.contentDescription = getString(contentDescRes)
        binding.btnRepeat.imageTintList = ColorStateList.valueOf(getThemeColor(tintAttr))
    }

    private fun updateShuffleButton(isEnabled: Boolean) {
        if (view == null) return
        val contentDescRes: Int
        @AttrRes val tintAttr: Int

        if (isEnabled) {
            contentDescRes = R.string.action_shuffle_on
            tintAttr = com.google.android.material.R.attr.colorPrimary
        } else {
            contentDescRes = R.string.action_shuffle_off
            tintAttr = com.google.android.material.R.attr.colorOnSurfaceVariant
        }
        binding.btnShuffleBottom.contentDescription = getString(contentDescRes)
        binding.btnShuffleBottom.imageTintList = ColorStateList.valueOf(getThemeColor(tintAttr))
    }

    private fun updateSpeedButton(speed: Float) {
        if (view == null) return
        val speedText = String.format(Locale.US, "%.1fx", speed)
        Log.i(TAG, "updateSpeedButton called with speed: $speed. Formatted text: $speedText")
        // Burada btnActionSpeed-in UI-sini yeniləyin. Məsələn, tint:
        val isActiveSpeed = speed != 1.0f
        val tintAttr = if (isActiveSpeed) com.google.android.material.R.attr.colorPrimary else com.google.android.material.R.attr.colorOnSurfaceVariant
        binding.btnActionSpeed.imageTintList = ColorStateList.valueOf(getThemeColor(tintAttr))
        Log.d(TAG, "Speed button tint updated based on speed $speed.")
        // İstəsəniz, düymənin özünün və ya yanındakı bir TextView-in mətnini dəyişin:
        // binding.someTextViewNextToSpeedButton.text = speedText
    }

    private fun getNextRepeatMode(currentMode: RepeatMode): RepeatMode {
        return when (currentMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    private fun formatDuration(durationMs: Long): String {
        val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs)
        val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) -
                TimeUnit.MINUTES.toSeconds(minutes)
        return String.format("%02d:%02d", minutes, seconds)
    }

    private fun showDeleteConfirmationDialog(song: Music) {
        // View yoxlaması əlavə etmək olar, amma dialoqlar adətən problem yaratmır
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_song_confirmation_title)
            .setMessage(getString(R.string.delete_song_confirmation_message, song.title))
            .setPositiveButton(R.string.action_delete) { dialog, _ ->
                Log.d(TAG, "Delete confirmed for: ${song.title}")
                viewModel.deleteSong(song)
                // Fraqmenti bağlamaq üçün activity-dən istifadə edirik, çünki
                // mahnı silindikdən sonra bu ekranda qalmaq mənasızdır.
                activity?.supportFragmentManager?.popBackStack()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.action_cancel) { dialog, _ ->
                Log.d(TAG, "Delete cancelled.")
                dialog.dismiss()
            }
            .show()
    }

    private fun shareTrack(track: Music) {
        // View yoxlaması əlavə etmək olar, amma intentlər adətən problem yaratmır
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, track.contentUri)
                putExtra(Intent.EXTRA_TITLE, track.title)
                putExtra(Intent.EXTRA_SUBJECT, "${track.title} - ${track.artist}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_song_via)))
        } catch (e: Exception) {
            Log.e(TAG, "Error sharing track: ${e.localizedMessage}", e)
            Toast.makeText(requireContext(), getString(R.string.error_sharing_song), Toast.LENGTH_SHORT).show()
        }
    }

    private fun getThemeColor(@AttrRes attrId: Int): Int {
        val typedValue = TypedValue()
        // theme null ola bilər, əgər fragment düzgün qoşulmayıbsa
        context?.theme?.resolveAttribute(attrId, typedValue, true)
        return typedValue.data
    }

    override fun onPlaybackSpeedSelected(speed: Float) {
        Log.i(TAG, "FullScreenPlayerFragment: onPlaybackSpeedSelected CALLED with speed: $speed")
        if (playbackManager == null) {
            Log.e(TAG, "FullScreenPlayerFragment: playbackManager is NULL in onPlaybackSpeedSelected! Cannot set speed.")
            Toast.makeText(requireContext(), "Error: Playback manager not available.", Toast.LENGTH_SHORT).show()
            return
        }
        Log.d(TAG, "FullScreenPlayerFragment: Calling playbackManager.setPlaybackSpeed($speed)")
        playbackManager?.setPlaybackSpeed(speed)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Log.d(TAG, "onDestroyView: Setting binding to null.")
        // OnTouchListener-i silmək lazım ola bilər, əgər binding.root istifadə olunursa
        // binding.root.setOnTouchListener(null) // Ancaq binding artıq null olduğu üçün birbaşa erişim yoxdur.
        // _binding null edildikdən sonra listener avtomatik təmizlənməlidir.
        _binding = null // View Binding qaydalarına görə null etmək vacibdir
    }
}