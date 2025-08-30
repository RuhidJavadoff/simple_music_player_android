package com.ruhidjavadoff.sadmusiqialar.utils

import android.util.Log
import android.view.View
// Coil Listener üçün importlar
import coil.request.ErrorResult
import coil.request.SuccessResult
import coil.load
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.databinding.FooterMiniPlayerBinding
import androidx.media3.session.MediaController // MediaController üçün import (əgər istifadə olunacaqsa)


class MiniPlayerManager(
    private val binding: FooterMiniPlayerBinding
) {
    private val TAG = "MiniPlayerManager"
    private var mediaController: MediaController? = null

    init {
        setupClickListeners()
        // Başlanğıcda gizli olması MainActivity-də idarə olunur
        // binding.root.visibility = View.GONE // Bu sətir silindi
    }

    // Bu metod artıq birbaşa istifadə olunmur, amma qala bilər
    fun setMediaController(controller: MediaController?) {
        this.mediaController = controller
        Log.d(TAG, "MediaController set edildi: $controller")
        updatePlayPauseButtonState()
    }

    // DƏYİŞİKLİK: Görünürlük məntiqi çıxarıldı
    fun updateTrackInfo(track: Music?) {
        if (track != null) {
            // Görünürlüyü burada dəyişmirik! MainActivity bunu edir.
            // if (binding.root.visibility == View.GONE) {
            //     binding.root.visibility = View.VISIBLE
            //     Log.d(TAG, "updateTrackInfo: Mini player görünən edildi.")
            // }
            binding.txtMiniPlayerTitle.text = track.title
            binding.txtMiniPlayerArtistAlbum.text = track.artist // Və ya album və ya hər ikisi
            binding.txtMiniPlayerTitle.isSelected = true

            val artUriToLoad = track.albumArtUri ?: track.contentUri
            Log.d(TAG, "MiniPlayer: Loading art for ${track.title}. URI: $artUriToLoad")

            binding.imgMiniPlayerAlbumArt.load(artUriToLoad) {
                placeholder(R.drawable.ic_default_music_icon)
                error(R.drawable.ic_default_music_icon)
                crossfade(true)
                listener(
                    onSuccess = { _, result ->
                        Log.d(TAG, "MiniPlayer Coil: Success - ${result.request.data}")
                    },
                    onError = { _, result ->
                        Log.e(TAG, "MiniPlayer Coil: Error - ${result.request.data}", result.throwable)
                        // İkinci cəhd (contentUri) artıq lazım olmaya bilər, çünki əsas URI hər ikisini əhatə edir
                    }
                )
            }
            updatePlayPauseButtonState() // Play/Pause düyməsini yenilə
            Log.d(TAG, "updateTrackInfo: UI yeniləndi - ${track.title}")
        }
        // Əgər track null olarsa, görünürlüyü MainActivity idarə edəcək.
        // else {
        //     binding.root.visibility = View.GONE // Bu sətir silindi
        //     Log.d(TAG, "updateTrackInfo: Trek null olduğu üçün mini player gizlədildi.")
        // }
    }

    fun updatePlaybackState(isPlaying: Boolean) {
        Log.d(TAG, "updatePlaybackState çağırıldı: isPlaying = $isPlaying")
        val drawableRes = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        binding.btnMiniPlayerPlayPause.setImageResource(drawableRes)
    }

    // Bu metod hələ də istifadə oluna bilər
    fun showBuffering(isBuffering: Boolean) {
        binding.miniPlayerLoadingIndicator?.visibility = if (isBuffering) View.VISIBLE else View.GONE
    }

    private fun setupClickListeners() {
        Log.d(TAG, "Klik dinləyiciləri qurulur...")
        // Klik dinləyiciləri MainActivity-də təyin olunduğu üçün burada təkrarlamaya ehtiyac yoxdur.
        // Əgər bütün klik məntiqi burada idarə olunacaqsa, MainActivity-dəki müvafiq listener-lər silinməlidir.
        // Hazırda MainActivity-də qaldığı üçün buradakıları şərhə alıram:

        /*
        binding.btnMiniPlayerPlayPause.setOnClickListener {
            mediaController?.let { controller ->
                if (controller.isPlaying) {
                    controller.pause()
                    Log.d(TAG, "Pause düyməsi basıldı (MiniPlayerManager).")
                } else {
                    controller.play()
                    Log.d(TAG, "Play düyməsi basıldı (MiniPlayerManager).")
                }
            } ?: Log.w(TAG, "Play/Pause basıldı amma MediaController null idi (MiniPlayerManager).")
        }

        binding.btnMiniPlayerNext.setOnClickListener {
            mediaController?.let { controller ->
                if (controller.hasNextMediaItem()) {
                    controller.seekToNextMediaItem()
                    Log.d(TAG, "Next düyməsi basıldı (MiniPlayerManager).")
                } else {
                    Log.d(TAG, "Next düyməsi basıldı, amma növbəti trek yoxdur (MiniPlayerManager).")
                }
            } ?: Log.w(TAG, "Next basıldı amma MediaController null idi (MiniPlayerManager).")
        }

        binding.btnMiniPlayerPrevious.setOnClickListener {
            mediaController?.let { controller ->
                if (controller.hasPreviousMediaItem()) {
                    controller.seekToPreviousMediaItem()
                    Log.d(TAG, "Previous düyməsi basıldı (MiniPlayerManager).")
                } else {
                    Log.d(TAG, "Previous düyməsi basıldı, amma əvvəlki trek yoxdur (MiniPlayerManager).")
                }
            } ?: Log.w(TAG, "Previous basıldı amma MediaController null idi (MiniPlayerManager).")
        }

        binding.root.setOnClickListener {
            Log.d(TAG, "Mini pleyer klikləndi (MiniPlayerManager).")
            // Tam ekran pleyerə keçid MainActivity tərəfindən idarə olunur
        }
        */
    }

    // Bu metod hələ də daxili istifadə üçün faydalıdır
    private fun updatePlayPauseButtonState() {
        mediaController?.let {
            updatePlaybackState(it.isPlaying)
        }
    }
}
