package com.ruhidjavadoff.sadmusiqialar.playback

import android.content.Context
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer // Import ExoPlayer for specific methods
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper

/**
 * ExoPlayer üçün oxuma seçimlərini (Audio Focus, Gapless, Crossfade)
 * PrefsHelper-dən oxuyub tətbiq edən köməkçi sinif.
 */
@OptIn(UnstableApi::class) // AudioAttributes və digər eksperimental API-lər üçün
class PlaybackOptionsHandler(
    private val context: Context,
    private val player: Player // Ayarları tətbiq edəcəyi Player instansiyası
) {

    private val TAG = "PlaybackOptionsHandler"

    init {
        // Obyekt yaranan kimi ilkin ayarları tətbiq et
        applySettings()
    }

    /**
     * PrefsHelper-dən oxuma seçimlərini oxuyur və Player-ə tətbiq edir.
     */
    fun applySettings() {
        // Ayarları PrefsHelper-dən oxu
        val playWithOthers = PrefsHelper.getPlayWithOthers(context)
        val gaplessPlayback = PrefsHelper.getGaplessPlayback(context)
        val crossfadeSeconds = PrefsHelper.getCrossfadeSeconds(context)

        Log.d(TAG, "applySettings çağırıldı: PWO=$playWithOthers, Gapless=$gaplessPlayback, Crossfade=$crossfadeSeconds")

        // 1. Audio Fokus (Digər proqramlarla işləmə)
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build()
            // handleAudioFocus parametrini ayarlara görə təyin et
            player.setAudioAttributes(audioAttributes, playWithOthers)
            Log.d(TAG, "Audio attributes set with handleAudioFocus=$playWithOthers")
        } catch (e: Exception) {
            Log.e(TAG, "Error setting AudioAttributes", e)
        }

        // 2. Boşluqsuz oynatma
        try {
            if (player is ExoPlayer) { // Cast the Player to ExoPlayer
                player.setSkipSilenceEnabled(gaplessPlayback)
                Log.d(TAG, "Gapless playback (setSkipSilenceEnabled) set to: $gaplessPlayback")
            } else {
                Log.w(TAG, "Player instance is not ExoPlayer. Cannot set skipSilenceEnabled.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting skipSilenceEnabled", e)
        }

        // 3. Keçid funksiyası (Crossfade)
        if (crossfadeSeconds > 0) {
            Log.i(TAG, "Crossfade tələb olunur: $crossfadeSeconds san (Hələ implementasiya olunmayıb)")
            // TODO: Implement crossfade logic if needed
        } else {
            Log.d(TAG, "Crossfade deaktivdir.")
        }
    }
}