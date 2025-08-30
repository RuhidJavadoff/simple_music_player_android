package com.ruhidjavadoff.sadmusiqialar.playback // Düzgün paket adı (əmin olun)

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem // MediaItem importu
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper

/**
 * ExoPlayer instansiyasını yaratmaq, konfiqurasiya etmək və idarə etmək üçün köməkçi sinif.
 * Bu sinif həmçinin pleyerin əsas vəziyyət dəyişikliklərini izləyir və PrefsHelper-ə yazır.
 */
@OptIn(UnstableApi::class)
class ExoPlayerHandler(private val context: Context) {

    private val TAG = "ExoPlayerHandlerLogs"
    lateinit var player: ExoPlayer
        private set

    val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            super.onIsPlayingChanged(isPlaying)
            Log.d(TAG, "ExoPlayerHandler Listener: onIsPlayingChanged - isPlaying: $isPlaying")
            if (!isPlaying) {
                saveCurrentPlayerStateToPrefs()
            }
        }


        override fun onPlaybackStateChanged(playbackState: Int) {
            super.onPlaybackStateChanged(playbackState)
            val stateString = when(playbackState) {
                Player.STATE_IDLE -> "IDLE"
                Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"
                Player.STATE_ENDED -> "ENDED"
                else -> "UNKNOWN_STATE ($playbackState)"
            }
            Log.d(TAG, "ExoPlayerHandler Listener: onPlaybackStateChanged - State: $stateString")
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                saveCurrentPlayerStateToPrefs()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            super.onMediaItemTransition(mediaItem, reason)
            val newMediaId = mediaItem?.mediaId
            val newIndex = if (::player.isInitialized && player.applicationLooper != null) player.currentMediaItemIndex else -1

            // === DÜZƏLİŞ: getMediaItemTransitionReasonString() əvəzinə manual when bloku ===
            val reasonString = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "AUTO"
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "SEEK"
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> "PLAYLIST_CHANGED"
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "REPEAT"
                else -> "UNKNOWN_REASON ($reason)"
            }
            // =======================================================================
            Log.d(TAG, "ExoPlayerHandler Listener: onMediaItemTransition - New Media ID: $newMediaId, New Index: $newIndex, Reason: $reasonString")

            var positionToSave: Long? = null

            when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> {
                    positionToSave = 0L
                    Log.i(TAG, "ExoPlayerHandler onMediaItemTransition (AUTO/REPEAT): Position will be saved as 0L.")
                }
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> {
                    Log.i(TAG, "ExoPlayerHandler onMediaItemTransition (PLAYLIST_CHANGED/SEEK): Position will be handled by current player state or explicit save.")
                }
                else -> {
                    Log.w(TAG, "ExoPlayerHandler onMediaItemTransition: Unknown transition reason: $reason. Position not explicitly saved here.")
                }
            }

            if (newIndex >= 0) {
                PrefsHelper.saveLastQueueIndex(context, newIndex)
            }
            PrefsHelper.saveLastTrackMediaId(context, newMediaId)

            if (positionToSave != null) {
                PrefsHelper.saveLastTrackPosition(context, positionToSave)
                Log.i(TAG, "ExoPlayerHandler onMediaItemTransition: Saved specific state to Prefs - MediaId: '$newMediaId', Index: $newIndex, Position: $positionToSave.")
            } else {
                Log.i(TAG, "ExoPlayerHandler onMediaItemTransition: Updated Prefs for MediaId: '$newMediaId', Index: $newIndex. Position not explicitly reset by this event.")
            }
        }
    }

    init {
        initializePlayer()
    }

    private fun initializePlayer() {
        if (::player.isInitialized && player.applicationLooper != null) {
            Log.w(TAG, "initializePlayer called but player already initialized.")
            return
        }
        player = ExoPlayer.Builder(context).build()
        Log.i(TAG, "ExoPlayer instance CREATED.")
        player.addListener(playerListener)
        Log.d(TAG, "ExoPlayerHandler's internal Player listener added to ExoPlayer instance.")
        applyPlaybackOptions()
    }

    fun applyPlaybackOptions() {
        if (!::player.isInitialized || player.applicationLooper == null) {
            Log.e(TAG, "applyPlaybackOptions called but player is not initialized or released!")
            return
        }

        val playWithOthers = PrefsHelper.getPlayWithOthers(context)
        val gaplessPlayback = PrefsHelper.getGaplessPlayback(context)
        val savedSpeed = PrefsHelper.getPlaybackSpeed(context)
        val savedRepeatMode = PrefsHelper.getRepeatMode(context)
        val savedShuffleMode = PrefsHelper.getShuffleMode(context)

        Log.i(TAG, "Applying playback options from Prefs: " +
                "PlayWithOthers=$playWithOthers, Gapless=$gaplessPlayback, " +
                "Speed=$savedSpeed, RepeatMode=$savedRepeatMode, ShuffleMode=$savedShuffleMode")

        try {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_SYSTEM)
                .build()

            player.setAudioAttributes(audioAttributes, playWithOthers)
        } catch (e: Exception) { Log.e(TAG, "Error setting AudioAttributes", e) }

        try {
            player.skipSilenceEnabled = gaplessPlayback
        } catch (e: Exception) { Log.e(TAG, "Error setting skipSilenceEnabled", e) }

        try {
            if (savedSpeed > 0) player.setPlaybackSpeed(savedSpeed)
            else player.setPlaybackSpeed(1.0f)
        } catch (e: Exception) { Log.e(TAG, "Error setting playback speed", e) }

        try {
            player.repeatMode = savedRepeatMode
        } catch (e: Exception) { Log.e(TAG, "Error setting repeat mode", e) }

        try {
            player.shuffleModeEnabled = savedShuffleMode
        } catch (e: Exception) { Log.e(TAG, "Error setting shuffle mode", e) }
        Log.d(TAG, "applyPlaybackOptions finished.")
    }

    fun saveCurrentPlayerStateToPrefs() {
        if (!::player.isInitialized || player.applicationLooper == null) {
            Log.w(TAG, "saveCurrentPlayerStateToPrefs: Player not ready, cannot save state.")
            return
        }

        if (player.playbackState != Player.STATE_IDLE && player.currentMediaItem != null) {
            val mediaId = player.currentMediaItem?.mediaId
            val index = player.currentMediaItemIndex
            val position = player.currentPosition

            if (!mediaId.isNullOrBlank() && index >= 0) {
                Log.i(TAG, "saveCurrentPlayerStateToPrefs: Saving MediaId=$mediaId, Index=$index, Position=$position")
                PrefsHelper.saveLastTrackMediaId(context, mediaId)
                PrefsHelper.saveLastQueueIndex(context, index)
                PrefsHelper.saveLastTrackPosition(context, position)
            } else {
                Log.w(TAG, "saveCurrentPlayerStateToPrefs: Invalid MediaId or Index. Not saving. MediaId=$mediaId, Index=$index")
            }
        } else {
            Log.d(TAG, "saveCurrentPlayerStateToPrefs: Player is IDLE or no currentMediaItem. Not saving state.")
        }
    }

    fun releasePlayer() {
        if (::player.isInitialized && player.applicationLooper != null) {
            try {
                player.removeListener(playerListener)
                Log.d(TAG, "ExoPlayerHandler's internal Player listener removed.")
                player.stop()
                player.clearMediaItems()
                player.release()
                Log.i(TAG, "ExoPlayer released successfully by ExoPlayerHandler.")
            } catch (e: Exception) {
                Log.e(TAG, "Error during ExoPlayer release in ExoPlayerHandler", e)
            }
        } else {
            Log.w(TAG, "releasePlayer called but player was not initialized or already released.")
        }
    }
}
