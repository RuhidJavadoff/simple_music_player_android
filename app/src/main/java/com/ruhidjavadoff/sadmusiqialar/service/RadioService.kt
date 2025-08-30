// File: com/ruhidjavadoff/sadmusiqialar/service/RadioService.kt
package com.ruhidjavadoff.sadmusiqialar.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.support.v4.media.session.PlaybackStateCompat // Stop action üçün
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Util // Import Util class for playbackStateToString
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import androidx.media3.session.MediaButtonReceiver
import com.google.common.collect.ImmutableList
import com.ruhidjavadoff.sadmusiqialar.MainActivity
import com.ruhidjavadoff.sadmusiqialar.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@UnstableApi
class RadioService : MediaSessionService() {

    private lateinit var exoPlayer: ExoPlayer
    private var mediaSession: MediaSession? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlayingFlow: StateFlow<Boolean> = _isPlaying.asStateFlow()
    private val _currentRadioDisplayName = MutableStateFlow<String?>(null)
    val currentRadioDisplayNameFlow: StateFlow<String?> = _currentRadioDisplayName.asStateFlow()
    private val _currentRadioId = MutableStateFlow<String?>(null)
    val currentRadioIdFlow: StateFlow<String?> = _currentRadioId.asStateFlow()
    private val _isLoading = MutableStateFlow(false)
    val isLoadingFlow: StateFlow<Boolean> = _isLoading.asStateFlow()
    private val _playerError = MutableStateFlow<String?>(null)
    val playerErrorFlow: StateFlow<String?> = _playerError.asStateFlow()

    private val serviceJob = SupervisorJob()
    // private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob) // Hazırda istifadə olunmur

    companion object {
        private const val TAG = "RadioMediaSvcLog"
        const val NOTIFICATION_ID = 201
        const val NOTIFICATION_CHANNEL_ID = "radio_media_session_channel_v3"
        const val NOTIFICATION_CHANNEL_NAME = "Radio İfası (Media V3)"

        const val ACTION_PLAY_RADIO_STREAM = "com.ruhidjavadoff.sadmusiqialar.ACTION_PLAY_RADIO_STREAM"
        const val ACTION_CUSTOM_STOP_SERVICE = "com.ruhidjavadoff.sadmusiqialar.ACTION_CUSTOM_STOP_SERVICE_RADIO"
        const val REQUEST_CODE_STOP_SERVICE = 1001

        const val EXTRA_RADIO_ID = "extra_radio_id"
        const val EXTRA_RADIO_NAME = "extra_radio_name"
        const val EXTRA_RADIO_BROADCASTER = "extra_radio_broadcaster"
        const val EXTRA_STREAM_URL = "extra_stream_url"
        const val EXTRA_ARTWORK_URL = "extra_artwork_url"
        const val EXTRA_GENRE = "extra_genre"
    }

    // DÜZƏLİŞ: RadioSessionCallback-dən artıq onPlayerStop metodu silindi.
    private inner class RadioSessionCallback : MediaSession.Callback {
        // MediaSession standart əmrləri (play, pause, stop) Player-ə ötürəcək.
        // Xüsusi davranış üçün lazım gələrsə, digər metodlar override edilə bilər.
        // Məsələn, MediaController-dən gələn xüsusi əmrləri idarə etmək üçün:
        // override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
        //     // ...
        //     return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        // }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate: RadioMediaSessionService yaradıldı.")
        createNotificationChannel()

        exoPlayer = ExoPlayer.Builder(this).build().apply {
            setWakeMode(C.WAKE_MODE_NETWORK)
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            setHandleAudioBecomingNoisy(true)
            addAnalyticsListener(EventLogger(null, "$TAG-ExoPlayer"))
            addListener(playerListener)
        }

        val immutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val sessionActivityPendingIntent = packageManager?.getLaunchIntentForPackage(packageName)?.let { sessionIntent ->
            PendingIntent.getActivity(this, 0, sessionIntent, PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag)
        }

        val mediaSessionBuilder = MediaSession.Builder(this, exoPlayer)
            .setId("RadioMediaSession_${System.currentTimeMillis()}")
            .setCallback(RadioSessionCallback())
        sessionActivityPendingIntent?.let { mediaSessionBuilder.setSessionActivity(it) } // Null yoxlaması ilə
        mediaSession = mediaSessionBuilder.build()

        setMediaNotificationProvider(object : MediaNotification.Provider {
            override fun createNotification(
                session: MediaSession,
                customLayout: ImmutableList<CommandButton>, // Düzgün tip
                actionFactory: MediaNotification.ActionFactory, // Düzgün tip
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                Log.d(TAG, "createNotification provider: Player isPlaying=${session.player.isPlaying}")
                return MediaNotification(NOTIFICATION_ID, buildRadioNotification(session))
            }

            override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean = false
        })
        Log.d(TAG, "ExoPlayer və MediaSession yaradıldı.")
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            Log.d(TAG, "[Player.Listener] onIsPlayingChanged: $isPlaying")
            _isPlaying.value = isPlaying
            mediaSession?.let { onUpdateNotification(it) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val stateString = when (playbackState) {
                Player.STATE_IDLE -> "STATE_IDLE"
                Player.STATE_BUFFERING -> "STATE_BUFFERING"
                Player.STATE_READY -> "STATE_READY"
                Player.STATE_ENDED -> "STATE_ENDED"
                else -> "UNKNOWN_STATE"
            }
            Log.d(TAG, "[Player.Listener] onPlaybackStateChanged: $stateString")
            _isLoading.value = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY && exoPlayer.playWhenReady) {
                _isPlaying.value = true
            }
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                _isPlaying.value = false
            }
            mediaSession?.let { onUpdateNotification(it) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "[Player.Listener] Player Error: ${error.message}", error)
            _playerError.value = error.message ?: "Bilinməyən pleyer xətası"
            _isPlaying.value = false
            _isLoading.value = false
            Log.e(TAG, "Player xətası! Radio və servis dayandırılır (onPlayerError).")
            customStopService()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val newTitle = mediaItem?.mediaMetadata?.title?.toString()
            val newId = mediaItem?.mediaId
            val reasonString = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "AUTO"
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> "PLAYLIST_CHANGED"
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "REPEAT"
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "SEEK"
                else -> "UNKNOWN"
            }
            Log.d(TAG, "[Player.Listener] onMediaItemTransition: New title=$newTitle, ID=$newId, Reason=$reasonString")
            _currentRadioDisplayName.value = newTitle
            _currentRadioId.value = newId
            mediaSession?.let { onUpdateNotification(it) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand: Action=$action, StartId=$startId")

        if (action == ACTION_PLAY_RADIO_STREAM) {
            val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL)
            val id = intent.getStringExtra(EXTRA_RADIO_ID) ?: streamUrl
            val name = intent.getStringExtra(EXTRA_RADIO_NAME)
            val broadcaster = intent.getStringExtra(EXTRA_RADIO_BROADCASTER)
            val artworkUrl = intent.getStringExtra(EXTRA_ARTWORK_URL)
            val genre = intent.getStringExtra(EXTRA_GENRE)

            if (streamUrl.isNullOrEmpty() || id.isNullOrEmpty()) {
                Log.e(TAG, "Stream URL və ya ID boşdur, ifa başlada bilmirik. URL: $streamUrl, ID: $id")
                customStopService()
                return START_NOT_STICKY
            }

            Log.i(TAG, "ACTION_PLAY_RADIO_STREAM: Ad='$name', Yayımçı='$broadcaster', URL='$streamUrl'")
            _currentRadioDisplayName.value = name
            _currentRadioId.value = id
            _playerError.value = null
            _isLoading.value = true

            val mediaMetadata = MediaMetadata.Builder()
                .setTitle(name ?: getString(R.string.unknown_radio_station_name))
                .setArtist(broadcaster ?: getString(R.string.unknown_artist))
                .setArtworkUri(if (artworkUrl != null) Uri.parse(artworkUrl) else null)
                .setGenre(genre)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .setIsPlayable(true)
                .build()

            val mediaItem = MediaItem.Builder()
                .setMediaId(id)
                .setUri(streamUrl)
                .setMediaMetadata(mediaMetadata)
                .build()

            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.play()
        } else if (action == ACTION_CUSTOM_STOP_SERVICE) {
            Log.i(TAG, "ACTION_CUSTOM_STOP_SERVICE alındı. Servis dayandırılır.")
            customStopService()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        Log.d(TAG, "onUpdateNotification çağırıldı. startInForegroundRequired: $startInForegroundRequired, isPlaying=${session.player.isPlaying}, mediaItem: ${session.player.currentMediaItem?.mediaId}")
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    @OptIn(UnstableApi::class)
    private fun buildRadioNotification(session: MediaSession): Notification {
        val player = session.player
        val metadata = player.currentMediaItem?.mediaMetadata
        val immutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

        val activityPendingIntent = packageManager?.getLaunchIntentForPackage(packageName)?.let { sessionIntent ->
            PendingIntent.getActivity(this, 0, sessionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag)
        }

        val stopServiceIntent = Intent(this, RadioService::class.java).apply {
            action = ACTION_CUSTOM_STOP_SERVICE
        }
        val stopServicePendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_STOP_SERVICE,
            stopServiceIntent,
            immutableFlag or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val mediaStyle = MediaStyleNotificationHelper.MediaStyle(session)
            .setShowCancelButton(true)
            .setCancelButtonIntent(stopServicePendingIntent)

        val notificationBuilder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(metadata?.title ?: getString(R.string.radio_is_playing))
            .setContentText(metadata?.artist ?: "")
            .setSubText(metadata?.genre ?: "")
            .setSmallIcon(R.drawable.ic_radio_tab)
            .setContentIntent(activityPendingIntent)
            .setDeleteIntent(stopServicePendingIntent)
            .setStyle(mediaStyle)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)

        return notificationBuilder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                NOTIFICATION_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Radio ifası üçün bildiriş kanalı"
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "Notification channel ($NOTIFICATION_CHANNEL_ID) created.")
        }
    }

    private fun customStopService() {
        Log.d(TAG, "customStopService çağırıldı.")
        if (::exoPlayer.isInitialized) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        _isPlaying.value = false
        _isLoading.value = false
        _currentRadioDisplayName.value = null
        _currentRadioId.value = null
        _playerError.value = null

        // DÜZƏLİŞ: isForegroundService referansı silindi.
        // MediaSessionService özü foreground vəziyyətini idarə edəcək.
        // stopSelf() çağırıldıqda, əgər servis foreground-da idisə, sistem onu çıxaracaq.
        Log.d(TAG, "Servis özünü dayandırır (stopSelf).")
        stopSelf() // Bu, onDestroy-u çağıracaq və MediaSessionService foreground-u idarə edəcək.
        Log.i(TAG, "Servis customStopService ilə tamamilə dayandırıldı (stopSelf çağırıldı).")
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy: RadioMediaSessionService məhv edilir.")
        mediaSession?.run {
            Log.d(TAG, "MediaSession və ExoPlayer release edilir...")
            if (::exoPlayer.isInitialized && this.player == exoPlayer) { // player-in bizim exoPlayer olduğundan əmin olaq
                exoPlayer.release() // ExoPlayer-i yalnız MediaSession player-i bizim instance isə release et
            } else if (::exoPlayer.isInitialized && this.player != exoPlayer) {
                Log.w(TAG, "MediaSession player-i bizim exoPlayer instance deyil. Yalnız bizim exoPlayer release edilir.")
                exoPlayer.release() // Bizim yaratdığımızı hər halda release et
            }
            release()
            mediaSession = null
            Log.d(TAG, "MediaSession release edildi.")
        } ?: run {
            if (::exoPlayer.isInitialized) {
                Log.w(TAG, "onDestroy: MediaSession null idi, yalnız ExoPlayer release edilir.")
                exoPlayer.release()
            }
        }
        // `exoPlayer.release()` yuxarıda artıq çağırıldığı üçün bu təkrar ola bilər,
        // amma əmin olmaq üçün lateinit property-ni yoxlamaqla çağırmaq olar.
        // if (::exoPlayer.isInitialized && exoPlayer.applicationLooper.thread.isAlive) { // Daha təhlükəsiz yoxlama
        //     exoPlayer.release()
        // }
        serviceJob.cancel()
        super.onDestroy()
        Log.i(TAG, "RadioMediaSessionService məhv edildi və resurslar azad edildi.")
    }
}