package com.ruhidjavadoff.sadmusiqialar.playback // Düzgün paket adı

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ruhidjavadoff.sadmusiqialar.utils.PlaybackManager // Sabitlər üçün import

/**
 * MediaSession obyektini yaratmaq və onun callback-lərini idarə etmək üçün köməkçi sinif.
 */
@OptIn(UnstableApi::class) // MediaSession.Callback üçün
class MediaSessionHandler(
    private val context: Context,
    private val player: Player, // ExoPlayer instansiyasını qəbul edir
    private val onSetSleepTimerCommand: (Int) -> Unit // SleepTimer əmrini emal etmək üçün callback
) {

    private val TAG = "MediaSessionHandler"
    lateinit var mediaSession: MediaSession
        private set

    // MediaSession Callback (Custom Command üçün)
    private val sessionCallback = object : MediaSession.Callback {
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            Log.d(TAG, "onCustomCommand alındı: ${customCommand.customAction}")
            if (customCommand.customAction == PlaybackManager.CUSTOM_COMMAND_SET_SLEEP_TIMER) {
                val durationMinutes = args.getInt(PlaybackManager.EXTRA_SLEEP_TIMER_MINUTES, -1)
                return if (durationMinutes >= 0) {
                    Log.i(TAG, "Sleep Timer əmri alındı: $durationMinutes dəqiqə")
                    // Servisdəki taymer funksiyasını callback vasitəsilə çağırırıq
                    onSetSleepTimerCommand(durationMinutes)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                } else {
                    Log.w(TAG, "Sleep Timer əmri alındı amma müddət səhvdir: $durationMinutes")
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                }
            }
            // Digər əmrlər üçün super-i çağırırıq
            return super.onCustomCommand(session, controller, customCommand, args)
                ?: Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }

        // TODO: Gələcəkdə digər callback metodlarını da override etmək olar
        // override fun onConnect(...)
        // override fun onPostConnect(...)
        // override fun onDisconnected(...)
    }

    // MediaSession-u yaradan funksiya
    fun initialize() {
        if (::mediaSession.isInitialized) {
            Log.w(TAG, "MediaSession artıq yaradılıb.")
            return
        }
        mediaSession = MediaSession.Builder(context, player)
            .setCallback(sessionCallback) // Callback əlavə edildi
            .build()
        Log.d(TAG, "MediaSession yaradıldı (Callback ilə).")
    }

    // MediaSession resurslarını azad edən funksiya
    fun release() {
        if (::mediaSession.isInitialized) {
            mediaSession.release()
            Log.d(TAG, "MediaSession azad edildi.")
            // mediaSession referansını təmizləmək lazım deyil, çünki lateinit var
        }
    }
}
