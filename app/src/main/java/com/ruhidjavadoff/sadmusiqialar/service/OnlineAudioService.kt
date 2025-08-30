package com.ruhidjavadoff.sadmusiqialar.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle // Bu import istifadə olunmur, amma orijinal kodda var idi
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import coil.imageLoader
import coil.request.ImageRequest
import com.ruhidjavadoff.sadmusiqialar.MainActivity
import com.ruhidjavadoff.sadmusiqialar.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@UnstableApi
class OnlineAudioService : MediaSessionService() {

    private val TAG = "OnlineAudioServiceLog"

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var currentMediaMetadata: MediaMetadata? = null
    private var isForegroundServiceStarted = false // Foreground service status
    private var isCurrentlyForegroundService = false // Missing variable added

    inner class LocalBinder : Binder() {
        fun getService(): OnlineAudioService = this@OnlineAudioService
    }
    private val binder = LocalBinder()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPlayingMediaId = MutableStateFlow<String?>(null)
    val currentPlayingMediaId: StateFlow<String?> = _currentPlayingMediaId.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _playerError = MutableStateFlow<PlaybackException?>(null)
    val playerError: StateFlow<PlaybackException?> = _playerError.asStateFlow()

    private var positionUpdaterJob: Job? = null
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    companion object {
        const val NOTIFICATION_ID = 1235
        const val NOTIFICATION_CHANNEL_ID = "online_audio_playback_channel_v2"
        const val ACTION_PLAY_PAUSE = "com.ruhidjavadoff.sadmusiqialar.ACTION_PLAY_PAUSE"
        const val ACTION_STOP_SERVICE = "com.ruhidjavadoff.sadmusiqialar.ACTION_STOP_ONLINE_SERVICE"
        const val ACTION_START_PLAYBACK = "com.ruhidjavadoff.sadmusiqialar.ACTION_START_PLAYBACK"
        const val EXTRA_AUDIO_URL = "extra_audio_url"
        const val EXTRA_MEDIA_ID = "extra_media_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_THUMBNAIL_URL = "extra_thumbnail_url"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate: Service created.")
        Log.d(TAG, ">>> OnlineAudioService onCreate")
        initializePlayerAndMediaSession()
        createNotificationChannel()
    }

    private fun initializePlayerAndMediaSession() {
        if (exoPlayer == null) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build()

            exoPlayer = ExoPlayer.Builder(this).build().apply {
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
                addListener(playerListener)
            }
            Log.i(TAG, "ExoPlayer initialized.")
        }
        if (mediaSession == null) {
            val sessionActivityPendingIntent: PendingIntent? =
                packageManager?.getLaunchIntentForPackage(packageName)?.let { sessionIntent ->
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    PendingIntent.getActivity(this, 0, sessionIntent, flags)
                }

            mediaSession = MediaSession.Builder(this, exoPlayer!!)
                .setId("OnlineAudioPlayerSession_v2")
                .apply { sessionActivityPendingIntent?.let { setSessionActivity(it) } }
                .build()
            Log.i(TAG, "MediaSession initialized.")
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    fun playAudio(url: String, mediaId: String, title: String?, artist: String?, thumbnailUrl: String?) {
        if (url.isEmpty()) {
            Log.e(TAG, "playAudio: URL is empty.")
            return
        }
        Log.d(TAG, "playAudio called with URL: $url, Media ID: $mediaId, Title: $title")
        _currentPlayingMediaId.value = mediaId
        _playerError.value = null

        currentMediaMetadata = MediaMetadata.Builder()
            .setTitle(title ?: getString(R.string.unknown_title))
            .setArtist(artist ?: getString(R.string.unknown_artist))
            .setArtworkUri(if (thumbnailUrl != null) Uri.parse(thumbnailUrl) else null)
            // DİQQƏT: Orijinal kodunuzda MediaMetadata.Builder-ə mediaId təyin edilməmişdi.
            // Əgər problem davam edərsə, bura .setMediaId(mediaId) əlavə etməyi yoxlayın.
            .build()

        exoPlayer?.let { player ->
            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .setMediaId(mediaId) // MediaItem-ə mediaId təyin edilir
                .setMediaMetadata(currentMediaMetadata!!)
                .build()
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = true // This will trigger onIsPlayingChanged
        }
    }

    fun pauseAudio() {
        Log.d(TAG, "pauseAudio called.")
        exoPlayer?.pause()
    }

    fun resumeAudio() {
        Log.d(TAG, "resumeAudio called.")
        exoPlayer?.play()
    }

    fun stopPlayback() {
        Log.d(TAG, "stopPlayback called.")
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        _isPlaying.value = false
        _currentPlayingMediaId.value = null
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        currentMediaMetadata = null
        stopPositionUpdater()
        if (isCurrentlyForegroundService) {
            customStopForeground(true) // Remove notification
            isCurrentlyForegroundService = false
        }
    }

    fun stopServiceAndPlayback() {
        Log.d(TAG, "stopServiceAndPlayback called.")
        stopPlayback()
        stopSelf() // Completely stop the service
    }

    fun seekTo(positionMs: Long) {
        Log.d(TAG, "seekTo called with position: $positionMs")
        exoPlayer?.seekTo(positionMs)
        _currentPositionMs.value = positionMs
    }

    fun rewind(millis: Long) {
        exoPlayer?.let {
            val newPosition = (it.currentPosition - millis).coerceAtLeast(0L)
            seekTo(newPosition)
        }
    }

    fun forward(millis: Long) {
        exoPlayer?.let {
            val newPosition = (it.currentPosition + millis).coerceAtMost(it.duration.coerceAtLeast(0L))
            seekTo(newPosition)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlayingUpdate: Boolean) {
            _isPlaying.value = isPlayingUpdate
            Log.d(TAG, "onIsPlayingChanged: $isPlayingUpdate")
            if (isPlayingUpdate) {
                startPositionUpdater()
                startForegroundServiceWithNotification(
                    currentMediaMetadata?.title?.toString() ?: getString(R.string.now_playing),
                    currentMediaMetadata?.artist?.toString()
                )
            } else {
                stopPositionUpdater()
                if (exoPlayer?.playbackState != Player.STATE_ENDED) {
                    updateNotification(
                        currentMediaMetadata?.title?.toString() ?: getString(R.string.paused_playback),
                        currentMediaMetadata?.artist?.toString(),
                        isPlayingUpdate
                    )
                } else {
                    if (isCurrentlyForegroundService) {
                        customStopForeground(true)
                        isCurrentlyForegroundService = false
                    }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_IDLE -> Log.d(TAG, "Player State: IDLE")
                Player.STATE_BUFFERING -> Log.d(TAG, "Player State: BUFFERING")
                Player.STATE_READY -> {
                    Log.d(TAG, "Player State: READY")
                    _durationMs.value = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
                    updateNotification(
                        currentMediaMetadata?.title?.toString(),
                        currentMediaMetadata?.artist?.toString(),
                        exoPlayer?.isPlaying ?: false
                    )
                }
                Player.STATE_ENDED -> {
                    Log.d(TAG, "Player State: ENDED")
                    _isPlaying.value = false
                    _currentPositionMs.value = _durationMs.value
                    stopPositionUpdater()
                    // TODO: Notify ViewModel to move to next song or repeat
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // DİQQƏT: Orijinal kodunuzda _currentPlayingMediaId.value burada yenilənmirdi.
            // Əgər media dəyişirsə, _currentPlayingMediaId də yenilənməlidir.
            // Məsələn: _currentPlayingMediaId.value = mediaItem?.mediaId
            mediaItem?.mediaMetadata?.let {
                currentMediaMetadata = it
                // _currentPlayingMediaId.value = it.mediaId // Bunu əlavə etməyi yoxlayın
                updateNotification(it.title?.toString(), it.artist?.toString(), exoPlayer?.isPlaying ?: false)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Player Error: ${error.errorCodeName} - ${error.message}", error)
            _playerError.value = error
            stopPlayback()
        }
    }
// Davamı ikinci hissədə
// OnlineAudioService.kt - Hissə 2 (Birinci hissədən davam edir)
// ... class OnlineAudioService içində playerListener-dən sonra davam edir ...

    private fun startPositionUpdater() {
        stopPositionUpdater()
        if (_isPlaying.value) {
            positionUpdaterJob = serviceScope.launch {
                while (_isPlaying.value) {
                    _currentPositionMs.value = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    delay(1000)
                }
            }
        }
    }

    private fun stopPositionUpdater() {
        positionUpdaterJob?.cancel()
        positionUpdaterJob = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.online_audio_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW // For background operation
            )
            serviceChannel.description = getString(R.string.online_audio_notification_channel_desc)
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(serviceChannel)
            Log.d(TAG, "Notification channel created.")
        }
    }

    private fun startForegroundServiceWithNotification(title: String, artist: String? = null) {
        if (isCurrentlyForegroundService && exoPlayer?.isPlaying == true) {
            // If already in foreground and playing, just update the notification
            updateNotification(title, artist, true)
            return
        }

        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, pendingIntentFlags)

        val playPauseIntent = Intent(this, OnlineAudioService::class.java).apply { action = ACTION_PLAY_PAUSE }
        val playPausePendingIntent = PendingIntent.getService(this, 1, playPauseIntent, pendingIntentFlags)
        val playPauseIcon = if (exoPlayer?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play
        val playPauseTitle = if (exoPlayer?.isPlaying == true) getString(R.string.action_pause) else getString(R.string.action_play)

        val stopIntent = Intent(this, OnlineAudioService::class.java).apply { action = ACTION_STOP_SERVICE }
        val stopPendingIntent = PendingIntent.getService(this, 2, stopIntent, pendingIntentFlags)

        val notificationBuilder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(artist ?: "")
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .addAction(playPauseIcon, playPauseTitle, playPausePendingIntent)
            .addAction(R.drawable.ic_stop_notification, getString(R.string.action_stop), stopPendingIntent)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(mediaSession?.sessionCompatToken)
                .setShowActionsInCompactView(0, 1)
            )

        currentMediaMetadata?.artworkUri?.let { uri ->
            serviceScope.launch {
                try {
                    val request = ImageRequest.Builder(applicationContext)
                        .data(uri)
                        .target { drawable ->
                            val bitmap = drawable?.toBitmap(width = 128, height = 128)
                            notificationBuilder.setLargeIcon(bitmap)
                            if (!isCurrentlyForegroundService) { // Only when first moving to foreground
                                startForeground(NOTIFICATION_ID, notificationBuilder.build())
                                isCurrentlyForegroundService = true
                            } else { // If already in foreground, update notification
                                val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                                notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
                            }
                        }
                        .build()
                    applicationContext.imageLoader.execute(request)
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading artwork for notification", e)
                    if (!isCurrentlyForegroundService) {
                        startForeground(NOTIFICATION_ID, notificationBuilder.build())
                        isCurrentlyForegroundService = true
                    } else {
                        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
                    }
                }
            }
        } ?: run { // If artworkUri is null
            if (!isCurrentlyForegroundService) {
                startForeground(NOTIFICATION_ID, notificationBuilder.build())
                isCurrentlyForegroundService = true
            } else {
                val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
            }
        }
        Log.d(TAG, "startForegroundServiceWithNotification: Service in foreground, notification shown/updated.")
    }

    private fun updateNotification(title: String?, artist: String?, isPlaying: Boolean) {
        // Only update notification if foreground service is active
        if (!isCurrentlyForegroundService && !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)) return

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val playPauseIcon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        val playPauseTitle = if (isPlaying) getString(R.string.action_pause) else getString(R.string.action_play)

        val playPauseIntent = Intent(this, OnlineAudioService::class.java).apply { action = ACTION_PLAY_PAUSE }
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val playPausePendingIntent = PendingIntent.getService(this, 1, playPauseIntent, pendingIntentFlags)

        val stopIntent = Intent(this, OnlineAudioService::class.java).apply { action = ACTION_STOP_SERVICE }
        val stopPendingIntent = PendingIntent.getService(this, 2, stopIntent, pendingIntentFlags)

        val notificationBuilder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title ?: currentMediaMetadata?.title?.toString() ?: getString(R.string.online_player_notification_title))
            .setContentText(artist ?: currentMediaMetadata?.artist?.toString() ?: "")
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentIntent(
                packageManager?.getLaunchIntentForPackage(packageName)?.let { sessionIntent ->
                    PendingIntent.getActivity(this, 0, sessionIntent, pendingIntentFlags)
                }
            )
            .setOngoing(isPlaying) // Don't allow deletion while playing
            .clearActions() // Clear old actions and add new ones
            .addAction(playPauseIcon, playPauseTitle, playPausePendingIntent)
            .addAction(R.drawable.ic_stop_notification, getString(R.string.action_stop), stopPendingIntent)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(mediaSession?.sessionCompatToken)
                .setShowActionsInCompactView(0, 1)
            )

        currentMediaMetadata?.artworkUri?.let { uri ->
            serviceScope.launch {
                try {
                    val request = ImageRequest.Builder(applicationContext)
                        .data(uri)
                        .target { drawable ->
                            drawable?.toBitmap(128,128)?.let { notificationBuilder.setLargeIcon(it) }
                            notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
                        }
                        .build()
                    applicationContext.imageLoader.execute(request)
                } catch (e: Exception) {
                    notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
                }
            }
        } ?: notificationManager.notify(NOTIFICATION_ID, notificationBuilder.build())
        Log.d(TAG, "Notification updated. isPlaying: $isPlaying")
    }

    private fun customStopForeground(removeNotification: Boolean) {
        Log.d(TAG, "customStopForeground called with removeNotification: $removeNotification")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(removeNotification)
        }
        isCurrentlyForegroundService = false // Note that we're no longer in foreground
    }

    override fun onBind(intent: Intent?): IBinder {
        super.onBind(intent)
        Log.d(TAG, "onBind called, returning binder.")
        return binder
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.d(TAG, "onTaskRemoved: Stopping service if not playing and not foreground.")
        // If playback is not active and not in foreground, stop service
        if (exoPlayer?.isPlaying == false && !isCurrentlyForegroundService) {
            stopServiceAndPlayback()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand: Action: ${intent?.action}")
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                exoPlayer?.let {
                    if (it.isPlaying) {
                        it.pause()
                    } else {
                        it.play()
                    }
                }
            }
            ACTION_STOP_SERVICE -> {
                stopServiceAndPlayback()
                return START_NOT_STICKY // Stop service and don't restart
            }
            ACTION_START_PLAYBACK -> {
                val url = intent.getStringExtra(EXTRA_AUDIO_URL)
                val mediaId = intent.getStringExtra(EXTRA_MEDIA_ID)
                val title = intent.getStringExtra(EXTRA_TITLE)
                val artist = intent.getStringExtra(EXTRA_ARTIST)
                val thumbnailUrl = intent.getStringExtra(EXTRA_THUMBNAIL_URL)
                if (url != null && mediaId != null) {
                    playAudio(url, mediaId, title, artist, thumbnailUrl)
                } else {
                    Log.e(TAG, "onStartCommand: No URL or Media ID for ACTION_START_PLAYBACK.")
                    stopServiceAndPlayback() // Stop service if required info is missing
                }
            }
        }
        // We need to call MediaSessionService's onStartCommand to handle media buttons
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy: Service destroying.")
        exoPlayer?.release()
        exoPlayer = null
        mediaSession?.release()
        mediaSession = null
        serviceJob.cancel()
        Log.d(TAG, "ExoPlayer and MediaSession released.")
    }
}
