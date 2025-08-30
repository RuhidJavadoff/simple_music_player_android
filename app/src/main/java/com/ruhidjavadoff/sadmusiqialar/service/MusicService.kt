package com.ruhidjavadoff.sadmusiqialar.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ruhidjavadoff.sadmusiqialar.MainActivity
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.playback.ExoPlayerHandler
import com.ruhidjavadoff.sadmusiqialar.utils.SleepTimer
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper
import com.ruhidjavadoff.sadmusiqialar.widget.MusicAppWidget // Widget provider sinifinizi import edin
import kotlinx.coroutines.*
import kotlin.math.max
import kotlin.math.min

@UnstableApi
class MusicService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var exoPlayerHandler: ExoPlayerHandler
    private val TAG = "MusicServiceLogs"

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private lateinit var sleepTimer: SleepTimer

    private var crossfadeDurationSeconds: Int = 0
    private var positionCheckJob: Job? = null
    private var volumeRampJob: Job? = null
    private var isCrossfading: Boolean = false

    companion object {
        private const val NOTIFICATION_ID = 1001 // Bu, bildiriş üçün istifadə olunur
        private const val CHANNEL_ID = "music_playback_channel" // Bildiriş kanalı üçün ID
        const val ACTION_SET_SLEEP_TIMER = "com.ruhidjavadoff.sadmusiqialar.ACTION_SET_SLEEP_TIMER"
        const val ACTION_UPDATE_PLAYBACK_OPTIONS = "com.ruhidjavadoff.sadmusiqialar.ACTION_UPDATE_PLAYBACK_OPTIONS"

        // Bu sabitlər MusicAppWidget-də də var, ardıcıllıq üçün bir yerdən istinad etmək daha yaxşıdır.
        // Ancaq hələlik burada da qala bilər.
        const val CUSTOM_COMMAND_SET_SPEED = "com.ruhidjavadoff.sadmusiqialar.SET_SPEED"
        const val EXTRA_PLAYBACK_SPEED = "com.ruhidjavadoff.sadmusiqialar.PLAYBACK_SPEED"
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Service onCreate START")

        sleepTimer = SleepTimer(serviceScope)
        initializePlayer()
        applyCrossfadeOptions()
        initializeMediaSession()
        createNotificationChannel()

        if (::player.isInitialized) {
            player.addListener(servicePlayerListener)
            Log.d(TAG, "Player listener added.")
        } else {
            Log.e(TAG, "Player not initialized after initializePlayer() call in onCreate!")
            // stopSelf() // Player initialize oluna bilmirsə, servisi dayandırmaq məntiqli ola bilər
        }
        Log.i(TAG, "Service onCreate FINISHED.")
    }

    private fun initializePlayer() {
        Log.d(TAG, "initializePlayer: Creating ExoPlayerHandler...")
        try {
            exoPlayerHandler = ExoPlayerHandler(this)
            player = exoPlayerHandler.player
            Log.i(TAG, "initializePlayer: ExoPlayerHandler created and player instance obtained.")
        } catch (e: Exception) {
            Log.e(TAG, "Error during ExoPlayerHandler initialization", e)
            // TODO: Handle player initialization error (e.g., stop service?)
        }
    }

    private fun getMainActivityPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(
            this,
            0, // requestCode
            intent,
            pendingIntentFlags
        )
    }

    private fun initializeMediaSession() {
        if (!::player.isInitialized) {
            Log.e(TAG, "initializeMediaSession: Cannot initialize session, player is not ready!")
            return
        }
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
            .setSessionActivity(getMainActivityPendingIntent())
            .build()
        Log.i(TAG, "MediaSession initialized with callback and session activity.")
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            Log.i(TAG, "MediaSession.Callback: onConnect from controller: ${controller.packageName}")
            val availableSessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CUSTOM_COMMAND_SET_SPEED, Bundle.EMPTY))
                .build()
            Log.i(TAG, "MediaSession.Callback: Added custom commands to available commands.")
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(availableSessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            Log.i(TAG, "MusicService: onCustomCommand received. Command: '${customCommand.customAction}', Args: $args from controller: ${controller.packageName}")
            when (customCommand.customAction) {
                CUSTOM_COMMAND_SET_SPEED -> {
                    val speed = args.getFloat(EXTRA_PLAYBACK_SPEED, -1.0f)
                    if (speed < 0.25f || speed > 3.0f) {
                        Log.e(TAG, "MusicService: Invalid speed ($speed) received. Must be between 0.25 and 3.0.")
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                    }
                    if (::player.isInitialized) {
                        try {
                            player.setPlaybackSpeed(speed)
                            Log.i(TAG, "MusicService: Player speed SET to $speed successfully.")
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        } catch (e: Exception) {
                            Log.e(TAG, "MusicService: Error setting playback speed on player", e)
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_UNKNOWN))
                        }
                    } else {
                        Log.w(TAG, "MusicService: Player not initialized when trying to set speed.")
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_SESSION_DISCONNECTED))
                    }
                }
                else -> {
                    Log.w(TAG, "MusicService: Unknown or unhandled custom command '${customCommand.customAction}'")
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_INFO_SKIPPED))
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        if (mediaSession == null) {
            Log.w(TAG, "onGetSession called but mediaSession is null!")
        }
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand çağırıldı - Action: $action")

        if (!::player.isInitialized) {
            Log.e(TAG, "Player not initialized in onStartCommand. Action: $action ignored.")
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_SET_SLEEP_TIMER -> {
                val minutes = PrefsHelper.getSleepTimerMinutes(this)
                Log.d(TAG,"ACTION_SET_SLEEP_TIMER (onStartCommand) alındı. Müddət (Prefs-dən): $minutes dəqiqə.")
                if (minutes >= 0) {
                    setSleepTimerUsingUtility(minutes)
                } else {
                    Log.w(TAG, "Yanlış yuxu taymeri müddəti alındı: $minutes")
                }
            }
            ACTION_UPDATE_PLAYBACK_OPTIONS -> {
                Log.i(TAG, "ACTION_UPDATE_PLAYBACK_OPTIONS alındı. Seçimlər yenidən tətbiq edilir...")
                if(::exoPlayerHandler.isInitialized) {
                    exoPlayerHandler.applyPlaybackOptions()
                } else {
                    Log.e(TAG, "Seçimlər yenidən tətbiq edilə bilmədi, ExoPlayerHandler initialize olunmayıb!")
                }
                applyCrossfadeOptions()
            }
            MusicAppWidget.ACTION_PLAY_PAUSE_WIDGET -> {
                Log.d(TAG, "Vidjetdən ACTION_PLAY_PAUSE_WIDGET alındı.")
                if (player.isPlaying()) { // Dəyişiklik
                    player.pause()
                } else {
                    player.play()
                }
            }
            MusicAppWidget.ACTION_NEXT_WIDGET -> {
                Log.d(TAG, "Vidjetdən ACTION_NEXT_WIDGET alındı.")
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    if (!player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED) player.play() // Dəyişiklik
                } else {
                    Log.w(TAG, "Vidjet 'Next' kliklədi, amma növbəti mahnı yoxdur.")
                }
            }
            MusicAppWidget.ACTION_PREVIOUS_WIDGET -> {
                Log.d(TAG, "Vidjetdən ACTION_PREVIOUS_WIDGET alındı.")
                if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem()
                    if (!player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED) player.play() // Dəyişiklik
                } else {
                    Log.w(TAG, "Vidjet 'Previous' kliklədi, amma əvvəlki mahnı yoxdur.")
                }
            }
            else -> {
                Log.d(TAG, "Bilinməyən və ya standart action alındı: $action. Üst sinifə ötürülür.")
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

// ================= HİSSƏ 1 BİTDİ =================
// ================= HİSSƏ 2 BAŞLADI =================

    private fun setSleepTimerUsingUtility(durationMinutes: Int) {
        Log.i(TAG, "Setting sleep timer via utility: $durationMinutes minutes.")
        if (durationMinutes == 0) {
            sleepTimer.cancelTimer()
            Log.i(TAG, "Sleep timer cancelled as duration is 0.")
        } else {
            sleepTimer.startTimer(durationMinutes) {
                Log.i(TAG, "Sleep timer finished (via utility). Pausing player.")
                if (::player.isInitialized && player.isPlaying()) { // Dəyişiklik
                    player.pause()
                    updateWidgetInfoAndBroadcast()
                }
            }
        }
    }

    private fun cancelSleepTimerExplicitly() {
        Log.d(TAG, "Explicit request to cancel sleep timer via utility.")
        sleepTimer.cancelTimer()
    }

    private fun updateWidgetInfoAndBroadcast() {
        if (!::player.isInitialized) {
            Log.w(TAG, "updateWidgetInfoAndBroadcast: Player not initialized, cannot save widget info.")
            PrefsHelper.saveCurrentWidgetTrackInfo(applicationContext, null, false)
        } else {
            PrefsHelper.saveCurrentWidgetTrackInfo(applicationContext, player.getCurrentMediaItem(), player.isPlaying()) // Dəyişiklik
        }
        MusicAppWidget.sendUpdateBroadcast(applicationContext)
        Log.d(TAG, "Widget info saved to Prefs and update broadcast sent.")
    }

    private val servicePlayerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val stateStr = when(playbackState) {
                Player.STATE_IDLE -> "IDLE"
                Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"
                Player.STATE_ENDED -> "ENDED"
                else -> "UNKNOWN ($playbackState)"
            }
            Log.d(TAG, "Listener: onPlaybackStateChanged: $stateStr")
            updateWidgetInfoAndBroadcast()

            when (playbackState) {
                Player.STATE_ENDED -> {
                    Log.d(TAG, "Listener: Playback ended")
                    if (crossfadeDurationSeconds <= 0 && !isCrossfading) {
                        // Handled by ExoPlayer or MediaSessionService
                    } else if (isCrossfading) {
                        Log.d(TAG, "Listener: STATE_ENDED reached during crossfade.")
                    }
                }
                Player.STATE_READY -> {
                    if (::player.isInitialized && player.getPlayWhenReady()) { // Dəyişiklik
                        startPositionChecking()
                    }
                }
                Player.STATE_IDLE -> {
                    stopPositionChecking()
                    isCrossfading = false
                }
                Player.STATE_BUFFERING -> { Log.d(TAG, "Listener: Buffering...") }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val reasonString = when (reason) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "USER_REQUEST"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "AUDIO_FOCUS_LOSS"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "AUDIO_BECOMING_NOISY"
                Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
                Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "END_OF_MEDIA_ITEM"
                else -> "UNKNOWN_REASON_PWR ($reason)"
            }
            Log.d(TAG, "Listener: onPlayWhenReadyChanged: $playWhenReady, reason: $reasonString")
            updateWidgetInfoAndBroadcast()

            if (::player.isInitialized && playWhenReady && player.getPlaybackState() == Player.STATE_READY) { // Dəyişiklik
                startPositionChecking()
            } else if (!playWhenReady) {
                stopPositionChecking()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            super.onIsPlayingChanged(isPlaying)
            Log.d(TAG, "Listener: onIsPlayingChanged: $isPlaying.")
            updateWidgetInfoAndBroadcast()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            val reasonString = when (reason) {
                Player.DISCONTINUITY_REASON_AUTO_TRANSITION -> "AUTO_TRANSITION"
                Player.DISCONTINUITY_REASON_SEEK -> "SEEK"
                Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT -> "SEEK_ADJUSTMENT"
                Player.DISCONTINUITY_REASON_SKIP -> "SKIP"
                Player.DISCONTINUITY_REASON_REMOVE -> "REMOVE"
                Player.DISCONTINUITY_REASON_INTERNAL -> "INTERNAL"
                else -> "UNKNOWN_DISCONTINUITY ($reason)"
            }
            Log.d(TAG, "Listener: onPositionDiscontinuity, reason: $reasonString")

            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ||
                reason == Player.DISCONTINUITY_REASON_SEEK) {
                Log.d(TAG, "Position discontinuity relevant to crossfade. Resetting crossfade state.")
                volumeRampJob?.cancel()
                volumeRampJob = null
                isCrossfading = false
                if(::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(1.0f) // Dəyişiklik
                if (::player.isInitialized && player.isPlaying()) { // Dəyişiklik
                    startPositionChecking()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val reasonString = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "REPEAT"
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "AUTO"
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "SEEK"
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> "PLAYLIST_CHANGED"
                else -> "UNKNOWN_TRANSITION ($reason)"
            }
            Log.d(TAG, "Listener: onMediaItemTransition, new item: ${mediaItem?.mediaMetadata?.title}, reason: $reasonString")
            updateWidgetInfoAndBroadcast()

            isCrossfading = false
            if(::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(1.0f) // Dəyişiklik
            if (::player.isInitialized && player.isPlaying() && crossfadeDurationSeconds > 0) { // Dəyişiklik
                startPositionChecking()
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            super.onPlaybackParametersChanged(playbackParameters)
            Log.i(TAG, "MusicService Listener: Playback parameters changed by ExoPlayer. New Speed: ${playbackParameters.speed}")
        }

        override fun onPlayerError(error: PlaybackException) {
            super.onPlayerError(error)
            Log.e(TAG, "MusicService Listener: PlayerError - Code: ${error.errorCodeName}, Message: ${error.message}", error)
            PrefsHelper.saveCurrentWidgetTrackInfo(applicationContext, null, false)
            MusicAppWidget.sendUpdateBroadcast(applicationContext)
        }
    }

    private fun applyCrossfadeOptions() {
        if (!::player.isInitialized) {
            Log.w(TAG, "applyCrossfadeOptions: Player not ready.")
            return
        }
        crossfadeDurationSeconds = PrefsHelper.getCrossfadeSeconds(this)
        Log.d(TAG, "Applying Crossfade Options: Duration = $crossfadeDurationSeconds seconds")
        if (crossfadeDurationSeconds > 0 && player.isPlaying()) { // Dəyişiklik
            startPositionChecking()
        } else {
            stopPositionChecking()
        }
    }

    private fun startPositionChecking() {
        if (!::player.isInitialized || crossfadeDurationSeconds <= 0 || positionCheckJob?.isActive == true || isCrossfading) return
        Log.d(TAG, "Starting position checking coroutine for crossfade...")
        positionCheckJob = serviceScope.launch {
            while (isActive) {
                if (!::player.isInitialized || player.getApplicationLooper() == null) { // Dəyişiklik
                    Log.w(TAG, "Position checking: Player released or looper null, stopping coroutine.")
                    break
                }
                if (player.isPlaying() && !isCrossfading) { // Dəyişiklik
                    val duration = player.getDuration() // Dəyişiklik
                    val position = player.getCurrentPosition() // Dəyişiklik
                    if (duration > 0 && duration != C.TIME_UNSET) {
                        val remaining = duration - position
                        val crossfadeMillis = crossfadeDurationSeconds * 1000L
                        if (remaining in 1..crossfadeMillis) {
                            if (player.hasNextMediaItem()) {
                                Log.d(TAG, "Crossfade trigger condition met. Remaining: $remaining ms")
                                startCrossfade()
                            } else {
                                stopPositionChecking()
                            }
                        }
                    }
                }
                delay(250)
            }
            Log.d(TAG,"Position checking coroutine finished. Reason: isActive=$isActive")
        }
    }

    private fun stopPositionChecking() {
        if (positionCheckJob?.isActive == true) {
            Log.d(TAG, "Stopping position checking coroutine...")
            positionCheckJob?.cancel()
        }
        positionCheckJob = null
    }

    private fun startCrossfade() {
        if (!::player.isInitialized || player.getApplicationLooper() == null || isCrossfading || !player.hasNextMediaItem() || crossfadeDurationSeconds <= 0) { // Dəyişiklik
            Log.w(TAG, "startCrossfade called but conditions not met (playerInit=${::player.isInitialized}, isCrossfading=$isCrossfading, hasNext=${player.hasNextMediaItem()})")
            return
        }
        isCrossfading = true
        stopPositionChecking()
        volumeRampJob?.cancel()

        val fadeDurationMillis = (crossfadeDurationSeconds * 1000L) / 2
        val steps = 20
        val delayBetweenSteps = if (steps > 0) fadeDurationMillis / steps else fadeDurationMillis
        val volumeStep = if (steps > 0) 1.0f / steps else 1.0f

        Log.d(TAG, "Starting crossfade: ${crossfadeDurationSeconds}s total, ${fadeDurationMillis}ms per fade, $steps steps, $delayBetweenSteps ms delay, $volumeStep volStep")

        volumeRampJob = serviceScope.launch {
            try {
                Log.d(TAG, "Crossfade: Fading out current track...")
                for (i in 1..steps) { if (!isActive) break; player.setVolume(max(0f, 1.0f - (i * volumeStep))); delay(delayBetweenSteps) } // Dəyişiklik
                if(isActive && ::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(0f) // Dəyişiklik

                if (isActive && ::player.isInitialized && player.getApplicationLooper() != null && player.hasNextMediaItem()) { // Dəyişiklik
                    Log.d(TAG, "Crossfade: Seeking to next media item...")
                    player.seekToNextMediaItem()
                    if (!player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED) { // Dəyişiklik
                        player.play()
                    }

                    Log.d(TAG, "Crossfade: Fading in next track...")
                    for (i in 1..steps) { if (!isActive) break; player.setVolume(min(1.0f, i * volumeStep)); delay(delayBetweenSteps) } // Dəyişiklik
                    if(isActive && ::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(1.0f) // Dəyişiklik
                    Log.i(TAG, "Crossfade finished successfully.")
                } else if (isActive) {
                    Log.w(TAG, "Crossfade: Could not proceed to fade in. Restoring volume.")
                    if(::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(1.0f) // Dəyişiklik
                }
            } catch (e: CancellationException) {
                Log.d(TAG, "Crossfade coroutine cancelled. Restoring volume.")
                if(::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(1.0f) // Dəyişiklik
            }
            catch (e: Exception) {
                Log.e(TAG, "Error during crossfade. Restoring volume.", e)
                if(::player.isInitialized && player.getApplicationLooper() != null) player.setVolume(1.0f) // Dəyişiklik
            }
            finally {
                isCrossfading = false
                if (::player.isInitialized && player.isPlaying() && crossfadeDurationSeconds > 0) { // Dəyişiklik
                    startPositionChecking()
                }
                volumeRampJob = null
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, // Companion object-dən birbaşa istifadə olunur
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = getString(R.string.notification_channel_description)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
            Log.d(TAG, "Notification channel created.")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "Service onDestroy START")
        if(::player.isInitialized && player.getApplicationLooper() != null) { // Dəyişiklik
            try {
                PrefsHelper.saveCurrentWidgetTrackInfo(applicationContext, null, false)
                MusicAppWidget.sendUpdateBroadcast(applicationContext)
                player.removeListener(servicePlayerListener)
            } catch (e: Exception) {
                Log.e(TAG, "Error during player listener removal or final widget update in onDestroy", e)
            }
        }
        sleepTimer.cancelTimer()
        stopPositionChecking()
        volumeRampJob?.cancel()
        serviceJob.cancel()
        mediaSession?.apply {
            player.stop() // Pleyeri dayandır
            clearListener() // MediaSession daxili listener-ini təmizlə
            release()     // MediaSession-u azad et
        }

        mediaSession = null // Referansı null etmək

        if (::exoPlayerHandler.isInitialized) {
            exoPlayerHandler.releasePlayer() // Bu, player.release() metodunu çağıracaq
        }
        Log.i(TAG, "Service onDestroy FINISHED. All resources should be released.")
    }
}
