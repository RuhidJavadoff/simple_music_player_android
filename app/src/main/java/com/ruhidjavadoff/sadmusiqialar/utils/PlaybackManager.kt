package com.ruhidjavadoff.sadmusiqialar.utils

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters // Sürət üçün import
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.FutureCallback // Düzgün import
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.Music // Music data sinfinin importu
import com.ruhidjavadoff.sadmusiqialar.service.MusicService
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.RepeatMode // RepeatMode enumunu import et
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel // ViewModel importu
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext // withContext importu
import kotlinx.coroutines.Dispatchers // Dispatchers importu
import java.util.concurrent.ExecutionException
import kotlin.math.abs

@OptIn(UnstableApi::class)
class PlaybackManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val viewModel: MainViewModel
) {
    private val TAG = "PlaybackManagerLogs"

    private var mediaController: MediaController? = null
    private lateinit var controllerFuture: ListenableFuture<MediaController>

    // --- StateFlows ---
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentMediaId = MutableStateFlow<String?>(null)
    val currentMediaId: StateFlow<String?> = _currentMediaId.asStateFlow()

    private val _playbackPositionState = MutableStateFlow(0L to 0L)
    val playbackPositionState: StateFlow<Pair<Long, Long>> = _playbackPositionState.asStateFlow()

    private val _shuffleModeEnabled = MutableStateFlow(PrefsHelper.getShuffleMode(context))
    val shuffleModeEnabled: StateFlow<Boolean> = _shuffleModeEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(
        when (PrefsHelper.getRepeatMode(context)) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
    )
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(PrefsHelper.getPlaybackSpeed(context))
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private var positionUpdateJob: Job? = null

    companion object {
        const val CUSTOM_COMMAND_SET_SLEEP_TIMER = "com.ruhidjavadoff.sadmusiqialar.SET_SLEEP_TIMER"
        const val EXTRA_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
        const val CUSTOM_COMMAND_SET_SPEED = "com.ruhidjavadoff.sadmusiqialar.SET_SPEED"
        const val EXTRA_PLAYBACK_SPEED = "com.ruhidjavadoff.sadmusiqialar.PLAYBACK_SPEED"
        private const val POSITION_UPDATE_INTERVAL_MS = 500L
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            super.onIsPlayingChanged(isPlaying)
            Log.d(TAG, "PlayerListener: onIsPlayingChanged - isPlaying: $isPlaying")
            _isPlaying.value = isPlaying
            if (isPlaying) {
                startPositionUpdate()
            } else {
                saveCurrentPlayerStateToPrefs()
                stopPositionUpdate()
                updatePositionState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            super.onMediaItemTransition(mediaItem, reason)
            val newMediaId = mediaItem?.mediaId
            val newIndex = mediaController?.currentMediaItemIndex ?: -1
            Log.d(TAG, "PlayerListener: onMediaItemTransition - New Media ID: $newMediaId, New Index: $newIndex, Reason: $reason")

            val oldMediaId = _currentMediaId.value
            _currentMediaId.value = newMediaId

            if (newIndex >= 0 && (oldMediaId != newMediaId || (mediaController?.previousMediaItemIndex != newIndex))) {
                PrefsHelper.saveLastQueueIndex(context, newIndex)
                PrefsHelper.saveLastTrackMediaId(context, newMediaId)
                Log.i(TAG, "onMediaItemTransition: Updated Prefs for MediaId: '$newMediaId', Index: $newIndex. Position NOT reset here.")
            }

            updatePositionState()
            if (_isPlaying.value) {
                startPositionUpdate()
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
            Log.d(TAG, "PlayerListener: onPlaybackStateChanged - State: $stateString")

            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_IDLE) {
                updatePositionState()
            }
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                saveCurrentPlayerStateToPrefs()
                stopPositionUpdate()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            super.onPlayerError(error)
            Log.e(TAG, "PlayerListener: onPlayerError - Message: ${error.message}", error)
            Toast.makeText(context, context.getString(R.string.playback_error_message), Toast.LENGTH_SHORT).show()
            _isPlaying.value = false
            stopPositionUpdate()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            super.onShuffleModeEnabledChanged(shuffleModeEnabled)
            Log.d(TAG, "PlayerListener: onShuffleModeEnabledChanged - $shuffleModeEnabled. Saving to Prefs.")
            _shuffleModeEnabled.value = shuffleModeEnabled
            PrefsHelper.saveShuffleMode(context, shuffleModeEnabled)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            super.onRepeatModeChanged(repeatMode)
            val repeatModeEnum = when(repeatMode) {
                Player.REPEAT_MODE_OFF -> RepeatMode.OFF
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            Log.d(TAG, "PlayerListener: onRepeatModeChanged - $repeatModeEnum (Int value: $repeatMode). Saving to Prefs.")
            _repeatMode.value = repeatModeEnum
            PrefsHelper.saveRepeatMode(context, repeatMode)
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            super.onPlaybackParametersChanged(playbackParameters)
            Log.i(TAG, "PlayerListener: onPlaybackParametersChanged - New Speed: ${playbackParameters.speed}. Saving to Prefs.")
            _playbackSpeed.value = playbackParameters.speed
            PrefsHelper.savePlaybackSpeed(context, playbackParameters.speed)
        }
    }

// ================= HİSSƏ 1 BİTDİ =================
// ================= HİSSƏ 2 BAŞLADI =================

    // Asinxron yüklənən PrefsHelper məlumatlarını saxlamaq üçün data class
    private data class SavedPlaybackStateFromPrefs(
        val queueMediaIds: List<String>,
        val queueLastIndex: Int,
        val trackLastPosition: Long
    )

    fun connectToSession() {
        if (::controllerFuture.isInitialized && !controllerFuture.isDone || mediaController != null) {
            Log.d(TAG, "connectToSession: Already connecting or connected.")
            return
        }
        val serviceComponent = ComponentName(context.applicationContext, MusicService::class.java)
        val sessionToken = SessionToken(context.applicationContext, serviceComponent)
        Log.d(TAG, "connectToSession: SessionToken created: $sessionToken")

        try {
            controllerFuture = MediaController.Builder(context.applicationContext, sessionToken).buildAsync()
            controllerFuture.addListener({
                lifecycleOwner.lifecycleScope.launch { // Coroutine başladılır (əsas thread-də)
                    try {
                        mediaController = controllerFuture.get()
                        mediaController?.addListener(playerListener)
                        _isConnected.value = true

                        val mc = mediaController // Nullability üçün
                        val actualIsPlaying = mc?.isPlaying ?: false
                        val actualMediaId = mc?.currentMediaItem?.mediaId
                        val actualPlayerState = mc?.playbackState ?: Player.STATE_IDLE
                        val actualCurrentPosition = mc?.currentPosition ?: 0L
                        val actualCurrentIndexInPlayer = mc?.currentMediaItemIndex ?: -1
                        val actualPlayerStateString = when(actualPlayerState) {
                            Player.STATE_IDLE -> "IDLE"; Player.STATE_BUFFERING -> "BUFFERING"
                            Player.STATE_READY -> "READY"; Player.STATE_ENDED -> "ENDED"
                            else -> "UNKNOWN_STATE ($actualPlayerState)"
                        }
                        Log.i(TAG, "connectToSession: MediaController connected. " +
                                "Actual Live State from Service - IsPlaying: $actualIsPlaying, MediaId: $actualMediaId, " +
                                "PlayerState: $actualPlayerStateString, Pos: $actualCurrentPosition, PlayerIndex: $actualCurrentIndexInPlayer")

                        _isPlaying.value = actualIsPlaying
                        _currentMediaId.value = actualMediaId
                        _shuffleModeEnabled.value = mc?.shuffleModeEnabled ?: PrefsHelper.getShuffleMode(context)
                        _repeatMode.value = when (mc?.repeatMode ?: PrefsHelper.getRepeatMode(context)) {
                            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                            else -> RepeatMode.OFF
                        }
                        _playbackSpeed.value = mc?.playbackParameters?.speed ?: PrefsHelper.getPlaybackSpeed(context)
                        updatePositionState()
                        Log.i(TAG, "connectToSession: Synced PlaybackManager's StateFlows with live player state.")

                        Log.d(TAG, "connectToSession: Starting to load saved state from PrefsHelper asynchronously.")
                        val savedState = withContext(Dispatchers.IO) {
                            Log.d(TAG, "connectToSession: Loading Prefs on IO thread...")
                            SavedPlaybackStateFromPrefs(
                                queueMediaIds = PrefsHelper.getLastQueueMediaIds(context),
                                queueLastIndex = PrefsHelper.getLastQueueIndex(context),
                                trackLastPosition = PrefsHelper.getLastTrackPosition(context)
                            )
                        }
                        Log.d(TAG, "connectToSession: Finished loading saved state. Queue size: ${savedState.queueMediaIds.size}, Index: ${savedState.queueLastIndex}, Pos: ${savedState.trackLastPosition}")

                        if (actualPlayerState == Player.STATE_IDLE || actualMediaId == null) {
                            Log.i(TAG, "connectToSession: Player in service is IDLE or has no media. Attempting full restore from Prefs.")
                            if (savedState.queueMediaIds.isNotEmpty() && savedState.queueLastIndex >= 0) {
                                restoreQueue(savedState.queueMediaIds, savedState.queueLastIndex, savedState.trackLastPosition, autoPlay = false)
                            } else {
                                Log.i(TAG, "connectToSession: No valid saved queue/index in Prefs to restore. Player remains idle.")
                            }
                        } else { // Player servisdə aktivdir
                            Log.i(TAG, "connectToSession: Player in service is active (Live MediaId: $actualMediaId).")
                            var needsQueueRestore = true // Əvvəlcədən fərz edək ki, bərpa lazımdır

                            if (mc != null && savedState.queueMediaIds.isNotEmpty()) {
                                // Yoxlayaq: Servisdəki növbə bizim yadda saxladığımızla eynidirmi?
                                if (mc.mediaItemCount == savedState.queueMediaIds.size) {
                                    var queuesMatch = true
                                    for (i in 0 until mc.mediaItemCount) {
                                        if (mc.getMediaItemAt(i).mediaId != savedState.queueMediaIds[i]) {
                                            queuesMatch = false
                                            break
                                        }
                                    }
                                    if (queuesMatch && mc.currentMediaItem?.mediaId == actualMediaId && mc.currentMediaItemIndex == actualCurrentIndexInPlayer) {
                                        Log.i(TAG, "connectToSession: Service already has the correct queue and is at the correct item. No need to call setMediaItems.")
                                        needsQueueRestore = false // Növbə artıq düzgündür, bərpa lazım deyil
                                    } else if (queuesMatch) {
                                        Log.i(TAG, "connectToSession: Service has the same queue items, but might be at a different position or item. Will proceed to seek/set item if needed via restoreQueue logic.")
                                        // Bu halda restoreQueue yenə də çağırıla bilər, amma əsasən seek etmək üçün.
                                        // Ancaq `restoreQueue` həmişə `setMediaItems` edir. Bu məntiqi dəyişdirmək lazımdır.
                                        // Ən sadəsi, əgər növbə eynidirsə və sadəcə mövqe/indeks fərqlidirsə, setMediaItems etməməkdir.
                                        // Hal-hazırda, əgər eyni növbədirsə belə, amma indeks/mövqe fərqlidirsə, yenə də setMediaItems edilir.
                                        // Bu problemi daha sonra dəqiqləşdirmək olar. İndiki əsas məqsəd eyni vəziyyətdə tam setMediaItems etməməkdir.
                                    } else {
                                        Log.i(TAG, "connectToSession: Service queue content differs from saved state. Full restore needed.")
                                    }
                                } else {
                                    Log.i(TAG, "connectToSession: Service queue size (${mc.mediaItemCount}) differs from saved queue size (${savedState.queueMediaIds.size}). Full restore needed.")
                                }
                            } else if (mc != null && savedState.queueMediaIds.isEmpty() && mc.mediaItemCount > 0) {
                                // Saxlanmış növbə boşdur, amma pleyerdə nəsə var. Pleyeri təmizləmək üçün bərpa et.
                                Log.i(TAG, "connectToSession: Saved queue is empty, but player has items. Will restore with empty queue to clear.")
                                needsQueueRestore = true
                            } else if (savedState.queueMediaIds.isEmpty()) {
                                // Həm saxlanmış növbə boşdur, həm də pleyer aktivdir (amma bəlkə də boş). Heç nə etməyə ehtiyac yoxdur.
                                Log.i(TAG, "connectToSession: Player is active, but no saved queue in Prefs and no items to restore. Player continues with its current state.")
                                needsQueueRestore = false
                            }


                            if (needsQueueRestore) {
                                Log.i(TAG, "connectToSession: Proceeding with queue restore logic.")
                                val indexOfActualMediaIdInSavedQueue = savedState.queueMediaIds.indexOf(actualMediaId)
                                var targetIndexForRestore: Int
                                var targetPositionForRestore: Long // Long olmalıdır

                                if (indexOfActualMediaIdInSavedQueue != -1 && actualMediaId != null) {
                                    // Servisdəki cari mahnı bizim saxlanmış növbəmizdə varsa,
                                    // servisin cari indeksini və mövqesini prioritetləşdiririk.
                                    targetIndexForRestore = actualCurrentIndexInPlayer
                                    targetPositionForRestore = actualCurrentPosition
                                    Log.i(TAG, "connectToSession: Actual playing item '$actualMediaId' FOUND in saved queue. " +
                                            "Restoring queue using LIVE player index: $targetIndexForRestore and LIVE position: $targetPositionForRestore ms.")
                                } else {
                                    // Servisdəki mahnı saxlanmış növbədə yoxdursa və ya actualMediaId null-dırsa,
                                    // saxlanmış son vəziyyəti bərpa etməyə çalışırıq.
                                    Log.w(TAG, "connectToSession: Actual playing item '$actualMediaId' NOT FOUND in saved queue or actualMediaId is null. " +
                                            "Restoring saved queue from its own last known state (Index: ${savedState.queueLastIndex}, Pos: ${savedState.trackLastPosition}).")
                                    targetIndexForRestore = savedState.queueLastIndex
                                    targetPositionForRestore = savedState.trackLastPosition
                                }

                                // İndeksin və mövqenin düzgünlüyünü yoxlayaq
                                if (targetIndexForRestore < 0 || targetIndexForRestore >= savedState.queueMediaIds.size) {
                                    if (savedState.queueMediaIds.isNotEmpty()) {
                                        Log.w(TAG, "connectToSession: Target index ($targetIndexForRestore) for restore is out of bounds for saved queue size (${savedState.queueMediaIds.size}). Defaulting to 0.")
                                        targetIndexForRestore = 0
                                    } else {
                                        Log.w(TAG, "connectToSession: Target index ($targetIndexForRestore) for restore, but saved queue is empty. Cannot restore.")
                                        // Bu halda restoreQueue çağırılmamalıdır. Aşağıdakı if bloku bunu idarə edəcək.
                                    }
                                }

                                if (savedState.queueMediaIds.isNotEmpty() && targetIndexForRestore >= 0) { // Yalnız etibarlı növbə və indeks varsa
                                    restoreQueue(savedState.queueMediaIds, targetIndexForRestore, targetPositionForRestore, autoPlay = actualIsPlaying)
                                } else if (savedState.queueMediaIds.isEmpty() && actualMediaId != null){
                                    Log.i(TAG, "connectToSession: Saved queue is empty, but player has an active media. Clearing player queue by restoring empty list.")
                                    restoreQueue(emptyList(), 0, 0L, autoPlay = false) // Pleyeri təmizlə
                                    // Sonra lazım gələrsə, aktual mahnını tək element kimi əlavə etmək olar, amma bu mürəkkəbləşdirir.
                                    // Əsas məqsəd pleyerin saxlanmış boş növbəyə uyğunlaşmasıdır.
                                } else {
                                    Log.w(TAG, "connectToSession: Not restoring queue. Saved queue is empty or target index is invalid. Player state: $actualPlayerStateString, MediaId: $actualMediaId")
                                }
                            } else {
                                // Növbə bərpası lazım deyilsə (needsQueueRestore == false),
                                // amma pleyer dayanıbsa və əslində çalmalı idisə, onu başlat.
                                if (actualIsPlaying && mc != null && !mc.isPlaying &&
                                    (mc.playbackState == Player.STATE_READY || mc.playbackState == Player.STATE_BUFFERING)) {
                                    Log.i(TAG, "connectToSession: Queue is already correct. Player was playing and is ready/buffering but not playing. Issuing play().")
                                    mc.play()
                                }
                            }
                        }

                        // Bərpa əməliyyatından sonra (əgər edilibsə) və ya edilməyibsə belə,
                        // pleyer əvvəlcədən çalırdısa və indi çalmırsa (amma hazırdırsa), play et.
                        // Bu, xüsusilə restoreQueue çağırıldıqda və setMediaItems pleyeri dayandırdıqda vacibdir.
                        if (actualIsPlaying && mediaController?.isPlaying == false &&
                            (mediaController?.playbackState == Player.STATE_READY || mediaController?.playbackState == Player.STATE_BUFFERING)) {
                            Log.i(TAG, "connectToSession: Final check or post-restore. Player was playing and is now ready/buffering but not playing. Issuing play command.")
                            mediaController?.play()
                        }

                        if (mediaController?.isPlaying == true) {
                            startPositionUpdate()
                        }

                    } catch (e: ExecutionException) { handleConnectionError(e.cause ?: e) }
                    catch (e: InterruptedException) { Thread.currentThread().interrupt(); handleConnectionError(e) }
                    catch (e: Exception) { handleConnectionError(e) }
                } // Coroutine bloku bitir
            }, ContextCompat.getMainExecutor(context.applicationContext))
        } catch (e: Exception) {
            handleConnectionError(e)
        }
    }

    fun disconnectSession() {
        Log.d(TAG, "disconnectSession: UI is detaching from MediaController.")
        stopPositionUpdate()

        Log.i(TAG, "disconnectSession: UI disconnected. PlaybackManager will NOT save position/index to Prefs here. This is handled by PlayerListener in ExoPlayerHandler or Service lifecycle.")

        _isConnected.value = false
        // _isPlaying və _currentMediaId-ni dərhal sıfırlamaq UI-da "qırpınma" yarada bilər.
        // Əgər servis arxa fonda çalmağa davam edirsə, bu dəyərləri sıfırlamamaq daha yaxşıdır.
        // Lakin bu, UI məntiqini mürəkkəbləşdirir. Hazırkı vəziyyətdə qalsın.
        _isPlaying.value = false
        _currentMediaId.value = null
        _playbackPositionState.value = 0L to 0L


        if (::controllerFuture.isInitialized) {
            MediaController.releaseFuture(controllerFuture)
        }
        mediaController?.removeListener(playerListener)
        mediaController = null
        Log.i(TAG, "disconnectSession: MediaController resources released from PlaybackManager.")
    }

    private fun restoreQueue(mediaIdList: List<String>, targetIndexInList: Int, targetPositionMs: Long, autoPlay: Boolean) {
        if (mediaController == null || !_isConnected.value) {
            Log.e(TAG, "restoreQueue: Not connected, cannot restore.")
            return
        }
        // mediaIdList boş olsa belə setMediaItems çağırıla bilər (pleyeri təmizləmək üçün)
        Log.i(TAG, "restoreQueue: Building MediaItems for ${mediaIdList.size} IDs. TargetIndex: $targetIndexInList, TargetPos: $targetPositionMs, AutoPlay: $autoPlay")

        if (mediaIdList.isEmpty()) {
            Log.i(TAG, "restoreQueue: Media ID list is empty. Clearing player items and preparing.")
            mediaController?.setMediaItems(emptyList(), 0, 0L) // Pleyerdəki növbəni təmizlə
            mediaController?.prepare() // Boş növbə ilə prepare etmək pleyeri IDLE vəziyyətinə gətirəcək
            // autoPlay = false olmalıdır, çünki çalmağa bir şey yoxdur.
            if (autoPlay) Log.w(TAG, "restoreQueue: AutoPlay was true for an empty queue, playback will not start.")
            return
        }

        val musicListFromViewModel = viewModel.findTracksByMediaIds(mediaIdList)

        if (musicListFromViewModel.isEmpty() && mediaIdList.isNotEmpty()) {
            Log.e(TAG, "restoreQueue: ViewModel returned no tracks for ANY of the ${mediaIdList.size} media IDs. Cannot build MediaItems.")
            Toast.makeText(context, R.string.error_loading_queue_items, Toast.LENGTH_LONG).show()
            return
        }
        if (musicListFromViewModel.size != mediaIdList.size) {
            Log.w(TAG, "restoreQueue: Could not find all Music objects for saved media IDs. Found ${musicListFromViewModel.size}/${mediaIdList.size}. Proceeding with found items.")
        }
        if (musicListFromViewModel.isEmpty()) { // Bu yoxlama yuxarıdakı ilə birləşə bilər
            Log.w(TAG, "restoreQueue: No music items to build for the queue after ViewModel lookup.")
            return
        }

        try {
            val mediaItems = musicListFromViewModel.mapNotNull { music ->
                try {
                    val trackUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, music.id)
                    MediaItem.Builder()
                        .setMediaId(trackUri.toString())
                        .setUri(trackUri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(music.title).setArtist(music.artist)
                                .setAlbumTitle(music.album).setArtworkUri(music.albumArtUri ?: music.contentUri)
                                .build()
                        ).build()
                } catch (e: Exception) {
                    Log.e(TAG, "restoreQueue: Error creating MediaItem for Music ID ${music.id} ('${music.title}')", e)
                    null
                }
            }

            if (mediaItems.isEmpty()) {
                Log.e(TAG, "restoreQueue: Failed to create any valid MediaItems from the found music list, though musicListFromViewModel was not empty.")
                Toast.makeText(context, R.string.error_creating_media_items, Toast.LENGTH_SHORT).show()
                return
            }

            val validIndex = targetIndexInList.coerceIn(0, mediaItems.size - 1)
            val validPosition = targetPositionMs.coerceAtLeast(0L)

            if (validIndex != targetIndexInList) {
                Log.w(TAG, "restoreQueue: Original targetIndex ($targetIndexInList) was out of bounds for ${mediaItems.size} items. Using $validIndex.")
            }

            Log.d(TAG, "restoreQueue: Calling mediaController.setMediaItems with ${mediaItems.size} items, targetIndex: $validIndex, targetPosition: $validPosition ms.")
            mediaController?.setMediaItems(mediaItems, validIndex, validPosition)
            mediaController?.prepare()
            Log.i(TAG, "restoreQueue: SetMediaItems and Prepare commands sent.")

            if (autoPlay) {
                Log.i(TAG, "restoreQueue: AutoPlay is true, calling play().")
                mediaController?.play()
            }

        } catch (e: Exception) {
            Log.e(TAG, "restoreQueue: Error during media item processing or setting items to player", e)
            Toast.makeText(context, context.getString(R.string.error_restoring_queue_playback), Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCurrentPlayerStateToPrefs() {
        mediaController?.let { controller ->
            if (controller.playbackState != Player.STATE_IDLE && controller.currentMediaItem != null) {
                val mediaId = controller.currentMediaItem?.mediaId
                val index = controller.currentMediaItemIndex
                val position = controller.currentPosition

                if (!mediaId.isNullOrBlank() && index >= 0) {
                    // Əsas vəziyyət saxlama ExoPlayerHandler tərəfindən edilir.
                    // PlaybackManager-in listener-i əsasən UI ilə bağlı olan shuffle/repeat/speed kimi
                    // parametrləri və ya son mövqeni (əgər ExoPlayerHandler bunu etmirsə) saxlaya bilər.
                    // Hazırda ExoPlayerHandler mövqeni, indeksi və mediaId-ni saxlayır.
                    // Bu metodun PlaybackManager-də olması bir qədər artıqdır.
                    // Yalnız UI ilə birbaşa əlaqəli vəziyyətlər burada saxlanılmalıdır.
                    Log.d(TAG, "saveCurrentPlayerStateToPrefs (PM Listener): MediaId=$mediaId, Index=$index, Position=$position. Delegating actual save to ExoPlayerHandler's listener or specific parameter saves.")
                    // PrefsHelper.saveLastTrackPosition(context, position) // Yalnız mövqeni saxlamaq olar
                }
            }
        }
    }

    private fun stopPositionUpdate() {
        if (positionUpdateJob?.isActive == true) {
            Log.d(TAG, "Position update coroutine being cancelled.")
        }
        positionUpdateJob?.cancel()
        positionUpdateJob = null
    }

    fun playTrackFromList(track: Music, fullList: List<Music>) {
        if (!_isConnected.value || mediaController == null) {
            Log.w(TAG,"playTrackFromList: Not connected.")
            Toast.makeText(context, R.string.service_not_connected, Toast.LENGTH_SHORT).show()
            return
        }
        if (fullList.isEmpty()) {
            Log.w(TAG,"playTrackFromList: Provided list is empty.")
            return
        }
        mediaController?.let { controller ->
            val startIndex = fullList.indexOf(track).coerceAtLeast(0)
            val mediaItems = fullList.mapNotNull { music ->
                try {
                    val trackUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, music.id)
                    MediaItem.Builder().setMediaId(trackUri.toString()).setUri(trackUri)
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(music.title).setArtist(music.artist).setAlbumTitle(music.album).setArtworkUri(music.albumArtUri ?: music.contentUri).build())
                        .build()
                } catch (e: Exception) { Log.e(TAG, "Error creating MediaItem in playTrackFromList for ID ${music.id}", e); null }
            }
            if (mediaItems.isEmpty()) {
                Log.e(TAG, "playTrackFromList: Failed to create MediaItems."); return@let
            }
            val validStartIndex = if (startIndex < mediaItems.size) startIndex else 0

            Log.i(TAG, "playTrackFromList: Setting new queue. Size: ${mediaItems.size}, StartIndex: $validStartIndex, Track: ${track.title}")
            val mediaIdStrings = mediaItems.mapNotNull { it.mediaId }
            // Bu PrefsHelper yazmaları əsas thread-dədir, amma apply() asinxrondur.
            // Yenə də, mediaIdStrings.joinToString çox böyük siyahı üçün yavaş ola bilər.
            // Ən yaxşısı bu PrefsHelper.save... çağırışlarını da asinxron etməkdir.
            lifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                PrefsHelper.saveLastQueueMediaIds(context, mediaIdStrings)
                PrefsHelper.saveLastQueueIndex(context, validStartIndex)
                PrefsHelper.saveLastTrackPosition(context, 0L)
            }
            // PrefsHelper.saveLastTrackMediaId(context, mediaItems.getOrNull(validStartIndex)?.mediaId) // ExoPlayerHandler artıq bunu edir

            controller.setMediaItems(mediaItems, validStartIndex, 0L)
            controller.prepare()
            controller.play()
        }
    }

    fun play() {
        Log.d(TAG,"Play command requested.")
        if (mediaController?.isConnected == true) {
            val state = getPlayerState()
            if (state == Player.STATE_IDLE && (mediaController?.mediaItemCount ?: 0) > 0 && mediaController?.currentMediaItem != null) {
                Log.w(TAG, "Play requested but player is IDLE with items. Calling prepare().")
                mediaController?.prepare()
            } else if (state == Player.STATE_ENDED && (mediaController?.mediaItemCount ?: 0) > 0) {
                Log.w(TAG, "Play requested but player is ENDED. Seeking to beginning of current item (index ${mediaController?.currentMediaItemIndex}).")
                mediaController?.seekToDefaultPosition(mediaController?.currentMediaItemIndex ?: 0)
            }
            mediaController?.play()
        } else { Log.w(TAG, "Play: Not connected or controller is null.") }
    }

    fun pause() {
        Log.d(TAG,"Pause command requested.")
        if (mediaController?.isConnected == true) {
            mediaController?.pause()
        } else { Log.w(TAG, "Pause: Not connected or controller is null.") }
    }

    fun seekToNext() { Log.d(TAG,"SeekToNext requested."); mediaController?.seekToNextMediaItem() }
    fun seekToPrevious() { Log.d(TAG,"SeekToPrevious requested."); mediaController?.seekToPreviousMediaItem() }

    fun seekTo(positionMs: Long) {
        Log.d(TAG,"SeekTo requested: $positionMs ms")
        if (mediaController?.isConnected == true) {
            mediaController?.seekTo(positionMs)
            // Pleyerin vəziyyətini dərhal saxlamaq üçün ExoPlayerHandler-dəki listener-ə güvənirik.
            // PlaybackManager-in öz playerListener-i də saveCurrentPlayerStateToPrefs() çağırır,
            // amma bu əsasən mövqeni yeniləmək üçün ola bilər (əgər ExoPlayerHandler bunu dərhal etmirsə).
            // saveCurrentPlayerStateToPrefs() // Çağırmağa ehtiyac olmaya bilər
        } else {
            Log.w(TAG, "SeekTo: Not connected or controller is null.")
        }
    }

    fun setShuffleModeEnabled(enabled: Boolean) { if (mediaController?.isConnected == true) mediaController?.shuffleModeEnabled = enabled }
    fun setRepeatMode(repeatMode: RepeatMode) {
        if (mediaController?.isConnected == true) {
            mediaController?.repeatMode = when(repeatMode) {
                RepeatMode.OFF -> Player.REPEAT_MODE_OFF
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            }
        }
    }
    fun setPlaybackSpeed(speed: Float) {
        if (mediaController == null || !_isConnected.value) { Log.e(TAG, "setPlaybackSpeed: Not connected"); return }
        val clampedSpeed = speed.coerceIn(0.5f, 3.0f)
        val args = Bundle().apply { putFloat(EXTRA_PLAYBACK_SPEED, clampedSpeed) }
        val command = SessionCommand(CUSTOM_COMMAND_SET_SPEED, Bundle.EMPTY)
        mediaController?.sendCustomCommand(command, args)?.let {
            Futures.addCallback(it, object : FutureCallback<SessionResult> {
                override fun onSuccess(result: SessionResult?) {
                    if (result?.resultCode == SessionResult.RESULT_SUCCESS) {
                        Log.i(TAG, "setPlaybackSpeed: Command sent successfully to service.")
                        // UI-ı dərhal yeniləmək üçün (optimistik) və ya listener-i gözləmək
                        // _playbackSpeed.value = clampedSpeed // PlayerListener onPlaybackParametersChanged bunu edəcək
                    } else {
                        Log.w(TAG, "setPlaybackSpeed: Command failed at service with code: ${result?.resultCode}")
                        Toast.makeText(context, R.string.error_setting_playback_speed, Toast.LENGTH_SHORT).show()
                    }
                }
                override fun onFailure(t: Throwable) {
                    Log.e(TAG, "setPlaybackSpeed: Failed to send command.", t)
                    Toast.makeText(context, R.string.error_setting_playback_speed, Toast.LENGTH_SHORT).show()
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun getCurrentPlaybackSpeed(): Float = _playbackSpeed.value
    fun getCurrentPosition(): Long = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
    fun getDuration(): Long = mediaController?.duration?.takeIf { d -> d != C.TIME_UNSET } ?: 0L
    fun getPlayerState(): Int? = mediaController?.playbackState

    private fun startPositionUpdate() {
        stopPositionUpdate()
        if (!_isPlaying.value || mediaController == null || !lifecycleOwner.lifecycleScope.isActive) return

        positionUpdateJob = lifecycleOwner.lifecycleScope.launch {
            Log.d(TAG, "Position update coroutine STARTED.")
            while (isActive && _isPlaying.value) {
                updatePositionState()
                delay(POSITION_UPDATE_INTERVAL_MS)
            }
            Log.d(TAG, "Position update coroutine FINISHED (isActive=$isActive, isPlaying=${_isPlaying.value})")
        }
    }

    private fun updatePositionState() {
        mediaController?.let {
            val currentPos = it.currentPosition.coerceAtLeast(0L)
            val duration = it.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0L
            if (_playbackPositionState.value.first != currentPos || _playbackPositionState.value.second != duration) {
                _playbackPositionState.value = currentPos to duration
            }
        }
    }

    fun setSleepTimer(durationMinutes: Int) {
        if (mediaController == null || !_isConnected.value) {
            Log.e(TAG, "setSleepTimer: Not connected");
            Toast.makeText(context, context.getString(R.string.not_connected_error), Toast.LENGTH_SHORT).show()
            return
        }
        Log.i(TAG, "setSleepTimer: Requesting sleep timer for $durationMinutes minutes.")
        val args = Bundle().apply { putInt(EXTRA_SLEEP_TIMER_MINUTES, durationMinutes) }
        val command = SessionCommand(CUSTOM_COMMAND_SET_SLEEP_TIMER, Bundle.EMPTY)
        mediaController?.sendCustomCommand(command, args)?.let {
            Futures.addCallback(it, object : FutureCallback<SessionResult> {
                override fun onSuccess(result: SessionResult?) {
                    if (result?.resultCode == SessionResult.RESULT_SUCCESS) {
                        Log.i(TAG, "setSleepTimer: Command sent successfully.")
                        Toast.makeText(context, context.getString(R.string.sleep_timer_set_for_minutes, durationMinutes), Toast.LENGTH_SHORT).show()
                    } else {
                        Log.w(TAG, "setSleepTimer: Command failed at service with code: ${result?.resultCode}")
                        Toast.makeText(context, context.getString(R.string.error_setting_sleep_timer), Toast.LENGTH_SHORT).show()
                    }
                }
                override fun onFailure(t: Throwable) {
                    Log.e(TAG, "setSleepTimer: Failed to send command.", t)
                    Toast.makeText(context, context.getString(R.string.error_setting_sleep_timer), Toast.LENGTH_SHORT).show()
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    private fun handleConnectionError(e: Throwable) {
        Log.e(TAG, "MediaController connection/retrieval error", e)
        Toast.makeText(context, context.getString(R.string.connection_error_message), Toast.LENGTH_LONG).show()
        _isConnected.value = false
    }
}
// ================= HİSSƏ 2 BİTDİ =================