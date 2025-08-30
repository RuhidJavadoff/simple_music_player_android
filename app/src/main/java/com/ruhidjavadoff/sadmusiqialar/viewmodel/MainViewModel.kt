package com.ruhidjavadoff.sadmusiqialar.viewmodel

import android.app.Application
import android.content.ContentUris
import android.content.Context // Context üçün import əlavə edildi
import android.content.IntentSender // IntentSender üçün import
import android.os.Build // Build versiyasını yoxlamaq üçün
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Job // Job importu
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ruhidjavadoff.sadmusiqialar.R // R sinfi üçün import
import com.ruhidjavadoff.sadmusiqialar.data.Album
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.repository.DeletionResult // DeletionResult importu
import com.ruhidjavadoff.sadmusiqialar.repository.MusicRepository
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.SortOrder // SortOrder enumunun importu
import com.ruhidjavadoff.sadmusiqialar.utils.PlaybackManager
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper // PrefsHelper importu
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.lang.IllegalArgumentException // Exception üçün import

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "MainViewModelLogs"
    private val musicRepository = MusicRepository(application.applicationContext)
    var playbackManager: PlaybackManager? = null
        set(value) {
            if (field != value) {
                field = value
                if (value != null) {
                    Log.i(TAG,"PlaybackManager set in ViewModel. Starting to observe its currentMediaId.")
                    observePlaybackManagerMediaId()
                } else {
                    Log.i(TAG,"PlaybackManager cleared in ViewModel. Stopping mediaId listener.")
                    playbackManagerListenerJob?.cancel()
                    _playingMediaId.value = null
                }
            }
        }
    private val appCtx = application.applicationContext

    // --- StateFlows ---
    private val _originalMusicList = MutableStateFlow<List<Music>>(emptyList())
    val originalMusicList: StateFlow<List<Music>> = _originalMusicList.asStateFlow()

    private val _isLoading = MutableStateFlow<Boolean>(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _miniPlayerTrack = MutableStateFlow<Music?>(null)
    val miniPlayerTrack: StateFlow<Music?> = _miniPlayerTrack.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(
        try {
            val savedSortName = PrefsHelper.getSortOrderName(appCtx)
            Log.d(TAG, "Initializing _sortOrder. Read from Prefs: '$savedSortName'")
            SortOrder.valueOf(savedSortName)
        } catch (e: IllegalArgumentException) {
            val defaultSort = SortOrder.BY_A_TO_Z
            Log.w(TAG, "Invalid sort order name found in Prefs ('${PrefsHelper.getSortOrderName(appCtx)}'). Defaulting to $defaultSort.", e)
            defaultSort
        }
    )

    private val _albumList = MutableStateFlow<List<Album>>(emptyList())
    val albumList: StateFlow<List<Album>> = _albumList.asStateFlow()
    private val _isAlbumsLoading = MutableStateFlow<Boolean>(false)
    val isAlbumsLoading: StateFlow<Boolean> = _isAlbumsLoading.asStateFlow()

    private val _currentAlbumDetails = MutableStateFlow<Album?>(null)
    val currentAlbumDetails: StateFlow<Album?> = _currentAlbumDetails.asStateFlow()

    private val _albumDetailSongs = MutableStateFlow<List<Music>>(emptyList())
    val albumDetailSongs: StateFlow<List<Music>> = _albumDetailSongs.asStateFlow()

    private val _isAlbumDetailLoading = MutableStateFlow<Boolean>(false)
    val isAlbumDetailLoading: StateFlow<Boolean> = _isAlbumDetailLoading.asStateFlow()

    private val _songDeletionStatus = MutableStateFlow<Pair<Boolean, String?>>(false to null)
    val songDeletionStatus: StateFlow<Pair<Boolean, String?>> = _songDeletionStatus.asStateFlow()

    private val _multipleDeletionResult = MutableSharedFlow<String>()
    val multipleDeletionResult: SharedFlow<String> = _multipleDeletionResult.asSharedFlow()

    private val _deletionPendingIntent = MutableSharedFlow<IntentSender?>()
    val deletionPendingIntent: SharedFlow<IntentSender?> = _deletionPendingIntent.asSharedFlow()

    private val _playingMediaId = MutableStateFlow<String?>(null)
    val playingMediaId: StateFlow<String?> = _playingMediaId.asStateFlow()
    private var playbackManagerListenerJob: Job? = null


    init {
        Log.i(TAG, "ViewModel Initialized. Initial SortOrder from Prefs is: ${_sortOrder.value}")

        // === YENİ DİAQNOSTİK LOG: _originalMusicList-i izləmək üçün ===
        viewModelScope.launch {
            _originalMusicList.collect { list ->
                Log.i(TAG, ">>> DIAGNOSTIC: _originalMusicList Collector Emitted. Size: ${list.size}. IsEmpty: ${list.isEmpty()}.")
                // Əgər siyahı çox böyük deyilsə, ilk bir neçə elementi də loglaya bilərsiniz
                // if (list.isNotEmpty() && list.size < 3) {
                //     Log.d(TAG, ">>> DIAGNOSTIC: _originalMusicList First few titles: ${list.take(3).map { it.title }}")
                // }
            }
        }
        Log.i(TAG, "init: Collector for _originalMusicList changes has been started.")
        // ==============================================================
    }

    private fun observePlaybackManagerMediaId() {
        playbackManagerListenerJob?.cancel()
        playbackManagerListenerJob = viewModelScope.launch {
            Log.d(TAG, "Starting to observe PlaybackManager's currentMediaId...")
            playbackManager?.currentMediaId?.collectLatest { mediaId ->
                Log.d(TAG, "Observed PlaybackManager's currentMediaId: $mediaId")
                if (_playingMediaId.value != mediaId) {
                    _playingMediaId.value = mediaId
                    Log.i(TAG,"Updated internal playingMediaId StateFlow to: $mediaId")
                }
            } ?: Log.w(TAG, "PlaybackManager or its currentMediaId is null, cannot collect.")
        }
        Log.i(TAG, "observePlaybackManagerMediaId: Listener job started/restarted.")
    }

// ================= HİSSƏ 1 BİTDİ =================
// ================= HİSSƏ 2 BAŞLADI =================

    // UI-da göstəriləcək musiqi siyahısı (diaqnostik loglarla yenilənmiş)
    val musicList: StateFlow<List<Music>> = combine(
        _originalMusicList,
        _searchQuery,
        _sortOrder
    ) { originalList, query, order ->
        // === YENİLƏNMİŞ DİAQNOSTİK LOG ===
        Log.i(TAG, ">>> DIAGNOSTIC: musicList COMBINE block triggered. Inputs: originalList.size=${originalList.size}, query='$query', order=$order")
        // ================================

        val filteredList = if (query.isBlank()) {
            originalList
        } else {
            originalList.filter { music ->
                music.title.contains(query, ignoreCase = true) ||
                        music.artist.contains(query, ignoreCase = true) ||
                        music.album.contains(query, ignoreCase = true)
            }
        }
        val sortedList = when (order) {
            SortOrder.BY_A_TO_Z -> filteredList.sortedBy { it.title.lowercase() }
            SortOrder.BY_NEWEST -> filteredList.sortedByDescending { it.id }
            SortOrder.BY_DURATION -> filteredList.sortedByDescending { it.duration }
            SortOrder.BY_MOST_PLAYED -> filteredList // Hələ implement edilməyib
        }

        // === YENİLƏNMİŞ DİAQNOSTİK LOG ===
        Log.i(TAG, ">>> DIAGNOSTIC: musicList COMBINE: Emitting new sortedList. Size: ${sortedList.size}. (Based on originalList.size: ${originalList.size})")
        // ================================
        sortedList
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000), // Tələb olmayanda 5 saniyə sonra axını dayandırır
        initialValue = emptyList() // Başlanğıcda boş siyahı
    )

    fun setSearchQuery(query: String) {
        Log.d(TAG, "setSearchQuery called with: '$query'")
        _searchQuery.value = query
    }

    fun setSortOrder(sortOrder: SortOrder) {
        if (_sortOrder.value != sortOrder) {
            Log.i(TAG, "setSortOrder called. New sort order: $sortOrder (Previous: ${_sortOrder.value})")
            _sortOrder.value = sortOrder
            PrefsHelper.saveSortOrderName(appCtx, sortOrder.name)
            Log.i(TAG, "Saved sort order '${sortOrder.name}' to Prefs.")
        } else {
            Log.d(TAG, "setSortOrder called with the same order ($sortOrder). No change needed.")
        }
    }

    fun loadMusic(forceReload: Boolean = false) {
        // Əgər yükləmə artıq davam edirsə və ya siyahı doludursa və məcburi yükləmə tələb olunmursa, heç nə etmə
        if (!forceReload && (_isLoading.value || _originalMusicList.value.isNotEmpty())) {
            if (!forceReload && _originalMusicList.value.isNotEmpty()) {
                // Yükləmə bitmiş kimi göstər, çünki siyahı artıq doludur
                _isLoading.value = false
            }
            Log.d(TAG, "loadMusic: Skipped. isLoading: ${_isLoading.value}, listNotEmpty: ${_originalMusicList.value.isNotEmpty()}, forceReload: $forceReload")
            return
        }
        _isLoading.value = true
        Log.i(TAG, "loadMusic: Loading music... forceReload: $forceReload")
        viewModelScope.launch {
            try {
                val result = musicRepository.getMusicList()
                _originalMusicList.value = result // Bu, init-dəki _originalMusicList collector-u işə salacaq
                Log.i(TAG, "loadMusic: _originalMusicList UPDATED. New size: ${result.size}")
                loadAlbums(forceReload = true) // Musiqi yükləndikdən sonra albomları yenilə
            } catch (e: Exception) {
                Log.e(TAG, "Error loading music", e)
                _originalMusicList.value = emptyList() // Xəta baş verdikdə siyahını boşalt
            } finally {
                _isLoading.value = false
                Log.i(TAG,"loadMusic: Loading finished. isLoading set to false.")
            }
        }
    }

    fun loadAlbums(forceReload: Boolean = false) {
        val currentFavoritesCount = PrefsHelper.getFavoriteSongIds(appCtx).size
        val shouldReload = forceReload || _albumList.value.isEmpty() ||
                _albumList.value.find { it.id == -1L }?.numberOfSongs != currentFavoritesCount

        if (!shouldReload && !_isAlbumsLoading.value) {
            if(_albumList.value.isNotEmpty()) _isAlbumsLoading.value = false
            Log.d(TAG, "loadAlbums: Skipped. Reload needed: $shouldReload, isLoading: ${_isAlbumsLoading.value}")
            return
        }

        _isAlbumsLoading.value = true
        Log.i(TAG, "loadAlbums: Loading albums... forceReload: $forceReload, shouldReload: $shouldReload")
        viewModelScope.launch {
            try {
                val actualAlbums = musicRepository.getAlbumList()
                val favoritesTitle = getApplication<Application>().getString(R.string.favorites_album_title)
                val favoritesDescription = getApplication<Application>().getString(R.string.favorites_album_description)
                val updatedFavoritesCount = PrefsHelper.getFavoriteSongIds(appCtx).size
                val favoritesAlbum = Album(-1L, favoritesTitle, favoritesDescription, null, updatedFavoritesCount)
                _albumList.value = listOf(favoritesAlbum) + actualAlbums
                Log.i(TAG, "loadAlbums: Album list updated. Total size: ${_albumList.value.size}, Favorites count: $updatedFavoritesCount")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading albums in ViewModel", e)
                _albumList.value = emptyList()
            } finally {
                _isAlbumsLoading.value = false
                Log.i(TAG,"loadAlbums: Loading finished. isAlbumsLoading set to false.")
            }
        }
    }

    fun loadAlbumDetailsAndSongs(albumId: Long) {
        Log.d(TAG, "loadAlbumDetailsAndSongs called for albumId: $albumId")
        _isAlbumDetailLoading.value = true
        viewModelScope.launch {
            try {
                if (albumId == -1L) { // Favoritlər albomu
                    Log.d(TAG, "Loading favorites album details...")
                    val favoritesTitle = getApplication<Application>().getString(R.string.favorites_album_title)
                    val favoritesDescription = getApplication<Application>().getString(R.string.favorites_album_description)
                    val favoriteIds = PrefsHelper.getFavoriteSongIds(appCtx)
                    // Musiqi siyahısının yükləndiyinə əmin ol
                    if (_originalMusicList.value.isEmpty() && favoriteIds.isNotEmpty()) {
                        Log.w(TAG, "loadAlbumDetailsAndSongs (Favorites): Original music list is empty. Waiting for list to load...")
                        _originalMusicList.first { it.isNotEmpty() } // Gözlə
                        Log.i(TAG, "loadAlbumDetailsAndSongs (Favorites): Music list loaded. Proceeding.")
                    }
                    val favoriteSongs = _originalMusicList.value.filter { favoriteIds.contains(it.id.toString()) }
                    _currentAlbumDetails.value = Album( -1L, favoritesTitle, favoritesDescription, null, favoriteSongs.size )
                    _albumDetailSongs.value = favoriteSongs
                    Log.i(TAG, "Loaded favorites album details. Song count: ${favoriteSongs.size}")
                } else { // Digər albomlar
                    Log.d(TAG, "Loading details for regular album ID: $albumId")
                    val album = _albumList.value.find { it.id == albumId } ?: musicRepository.getAlbumById(albumId)
                    if (album != null) {
                        _currentAlbumDetails.value = album
                        _albumDetailSongs.value = musicRepository.getSongsForAlbum(albumId)
                        Log.i(TAG, "Loaded details for album '${album.title}'. Song count: ${_albumDetailSongs.value.size}")
                    } else {
                        Log.w(TAG, "loadAlbumDetailsAndSongs: Album not found for ID: $albumId")
                        _currentAlbumDetails.value = null; _albumDetailSongs.value = emptyList()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading album details for ID: $albumId", e)
                _currentAlbumDetails.value = null; _albumDetailSongs.value = emptyList()
            } finally {
                _isAlbumDetailLoading.value = false
                Log.i(TAG,"loadAlbumDetailsAndSongs: Loading finished for ID: $albumId. isAlbumDetailLoading set to false.")
            }
        }
    }

    fun playSpecificTrackFromList(track: Music, listToPlay: List<Music>) {
        Log.i(TAG, "playSpecificTrackFromList called for track '${track.title}'. List size: ${listToPlay.size}")
        _miniPlayerTrack.value = track
        playbackManager?.playTrackFromList(track, listToPlay)
    }

    fun onTrackSelected(music: Music?) {
        // Bu metod _playingMediaId dəyişdikdə observePlaybackManagerMediaId içindən də çağırıla bilər
        if (_miniPlayerTrack.value?.id != music?.id) {
            Log.i(TAG, "onTrackSelected: Updating miniPlayerTrack to '${music?.title ?: "null"}' (from current '${_miniPlayerTrack.value?.title ?: "null"}')")
            _miniPlayerTrack.value = music
        } else {
            Log.d(TAG, "onTrackSelected: Track is already '${music?.title}'. MiniPlayerTrack not updated.")
        }
    }

    fun findTrackByMediaId(mediaId: String?): Music? {
        if (mediaId == null) return null
        Log.d(TAG, "findTrackByMediaId searching for: $mediaId")
        val currentList = _originalMusicList.value
        if (currentList.isEmpty()){
            Log.w(TAG, "findTrackByMediaId: Original music list is empty! Cannot find track.")
            return null
        }
        val foundTrack = currentList.find {
            try {
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.id).toString() == mediaId
            } catch (e: Exception) {
                Log.e(TAG, "findTrackByMediaId: Error creating content URI for track ID ${it.id} during search", e)
                false
            }
        }
        if (foundTrack != null) {
            Log.i(TAG, "findTrackByMediaId: Found track '${foundTrack.title}' for mediaId $mediaId")
        } else {
            Log.w(TAG, "findTrackByMediaId: Track not found for mediaId $mediaId in a list of ${currentList.size} items.")
        }
        return foundTrack
    }

    fun setSleepTimer(durationMinutes: Int) { playbackManager?.setSleepTimer(durationMinutes) }
    fun isFavorite(songId: Long): Boolean { return PrefsHelper.isSongFavorite(appCtx, songId.toString()) }

    fun toggleFavoriteStatus(songId: Long, newFavoriteState: Boolean) {
        val songIdStr = songId.toString()
        val currentlyFavorite = PrefsHelper.isSongFavorite(appCtx, songIdStr)
        if (newFavoriteState == currentlyFavorite) {
            Log.d(TAG, "toggleFavoriteStatus: No change for $songId. State already $newFavoriteState.")
            return
        }
        if (newFavoriteState) {
            PrefsHelper.addFavoriteSongId(appCtx, songIdStr)
            Log.d(TAG, "toggleFavoriteStatus: Added $songId to favorites.")
        } else {
            PrefsHelper.removeFavoriteSongId(appCtx, songIdStr)
            Log.d(TAG, "toggleFavoriteStatus: Removed $songId from favorites.")
        }
        loadAlbums(forceReload = true)
        if (_currentAlbumDetails.value?.id == -1L) { // Əgər favoritlər albomu açıqdırsa, onu da yenilə
            loadAlbumDetailsAndSongs(-1L)
        }
    }

    fun deleteSong(songToDelete: Music) {
        viewModelScope.launch {
            Log.i(TAG, "deleteSong in ViewModel: Deleting '${songToDelete.title}'...")
            val deletionResult = musicRepository.deleteSong(songToDelete)
            handleDeletionResult(deletionResult, listOf(songToDelete))
        }
    }

    fun deleteMultipleSongs(songsToDelete: List<Music>) {
        if (songsToDelete.isEmpty()) return
        Log.i(TAG, "deleteMultipleSongs in ViewModel: Deleting ${songsToDelete.size} songs...")
        viewModelScope.launch {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val urisToDelete = songsToDelete.map { it.contentUri }
                    Log.d(TAG, "deleteMultipleSongs (API ${Build.VERSION.SDK_INT}): Creating delete request for ${urisToDelete.size} URIs.")
                    val pendingIntent = MediaStore.createDeleteRequest(appCtx.contentResolver, urisToDelete)
                    _deletionPendingIntent.emit(pendingIntent.intentSender)
                } catch (e: Exception) {
                    Log.e(TAG, "deleteMultipleSongs (API R+): Error creating delete request", e)
                    _multipleDeletionResult.emit("Çoxlu silmə tələbi yaradıla bilmədi: ${e.localizedMessage}")
                }
            } else {
                // ... (API < R üçün silmə məntiqi) ...
            }
        }
    }

    private fun handlePostDeletionUpdates(deletedSongs: List<Music>) {
        if (deletedSongs.isEmpty()) return
        Log.d(TAG, "handlePostDeletionUpdates: Updating UI after deleting ${deletedSongs.size} songs...")
        val deletedIds = deletedSongs.map { it.id }.toSet()
        val currentOriginalList = _originalMusicList.value
        val newOriginalList = currentOriginalList.filterNot { deletedIds.contains(it.id) }
        if (newOriginalList.size != currentOriginalList.size) {
            _originalMusicList.value = newOriginalList
            Log.i(TAG, "handlePostDeletionUpdates: _originalMusicList updated. New size: ${newOriginalList.size}.")
        }
        if (_miniPlayerTrack.value?.id in deletedIds) {
            _miniPlayerTrack.value = null
            playbackManager?.pause()
        }
        // Favoritlər və albomlar yenilənir (əvvəlki kod)
        val favoriteIds = PrefsHelper.getFavoriteSongIds(appCtx)
        val newFavoriteIds = favoriteIds.filterNot { deletedSongs.map { it.id.toString() }.contains(it) }
        if (newFavoriteIds.size != favoriteIds.size) {
            PrefsHelper.saveFavoriteSet(appCtx, newFavoriteIds.toSet())
            Log.i(TAG, "handlePostDeletionUpdates: Favorites updated. Forcing album reload.")
            loadAlbums(forceReload = true) // Favorit sayı dəyişdiyi üçün albomları yenilə
        } else if (deletedSongs.any { favoriteIds.contains(it.id.toString()) }) {
            // Silinən mahnı favoritlərdə olub və indi çıxarılıbsa, amma ümumi say dəyişməyibsə (başqa favorit yox idisə)
            // Yenə də albomları yeniləmək lazımdır ki, favorit albomu düzgün sayı göstərsin.
            loadAlbums(forceReload = true)
        }

        _currentAlbumDetails.value?.let { currentAlbum ->
            if (currentAlbum.id == -1L || _albumDetailSongs.value.any { deletedIds.contains(it.id) }) {
                Log.d(TAG, "handlePostDeletionUpdates: Reloading current album details (ID: ${currentAlbum.id}) as it might have changed.")
                loadAlbumDetailsAndSongs(currentAlbum.id)
            }
        }
        Log.d(TAG, "handlePostDeletionUpdates: Finished.")
    }

    private suspend fun handleDeletionResult(result: DeletionResult, deletedSongWrapper: List<Music>) {
        if (result.wasDeletedImmediately) {
            Log.i(TAG, "handleDeletionResult: '${result.songTitle}' deleted immediately.")
            handlePostDeletionUpdates(deletedSongWrapper)
            _songDeletionStatus.value = true to result.songTitle
        } else if (result.recoveryPendingIntent != null) {
            Log.w(TAG, "handleDeletionResult: Confirmation required for '${result.songTitle}'.")
            _deletionPendingIntent.emit(result.recoveryPendingIntent)
        } else {
            Log.e(TAG, "handleDeletionResult: Failed to delete '${result.songTitle}'. Error: ${result.errorMessage}")
            _songDeletionStatus.value = false to result.songTitle
        }
    }

    fun clearDeletionPendingIntent() { viewModelScope.launch { _deletionPendingIntent.emit(null) } }
    fun resetDeletionStatus() { _songDeletionStatus.value = false to null }
    fun confirmDeletionSuccess() { Log.i(TAG, "confirmDeletionSuccess: User confirmed deletion. Reloading music."); loadMusic(forceReload = true) }

    fun restoreLastPlaybackState(context: Context) {
        if (_miniPlayerTrack.value != null) {
            Log.d(TAG,"restoreLastPlaybackState: Skipping as mini player already has a track ('${_miniPlayerTrack.value?.title}').")
            return
        }
        viewModelScope.launch {
            val lastMediaId = PrefsHelper.getLastTrackMediaId(context)
            Log.i(TAG, "restoreLastPlaybackState: Trying to restore UI state for last track. Last Media ID from Prefs: $lastMediaId")
            if (!lastMediaId.isNullOrBlank()) {
                try {
                    Log.d(TAG, "restoreLastPlaybackState: Waiting for music list to load...")
                    _originalMusicList.first { it.isNotEmpty() }
                    Log.i(TAG, "restoreLastPlaybackState: Music list loaded (${_originalMusicList.value.size} items). Now searching for Media ID: $lastMediaId")
                    val foundTrack = findTrackByMediaId(lastMediaId)
                    if (foundTrack != null) {
                        if (_miniPlayerTrack.value == null) {
                            _miniPlayerTrack.value = foundTrack
                            Log.i(TAG, "restoreLastPlaybackState: Successfully updated mini player UI with last track '${foundTrack.title}'.")
                        }
                    } else {
                        Log.w(TAG, "restoreLastPlaybackState: Last track with Media ID '$lastMediaId' was not found in the loaded music list.")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "restoreLastPlaybackState: Error while waiting for list or finding track", e)
                }
            } else {
                Log.i(TAG, "restoreLastPlaybackState: No last track media ID found in Prefs. Nothing to restore for mini player UI.")
            }
        }
    }

    fun findTracksByMediaIds(mediaIdList: List<String>): List<Music> {
        Log.d(TAG, "findTracksByMediaIds called for ${mediaIdList.size} IDs.")
        val currentMusicList = _originalMusicList.value
        if (currentMusicList.isEmpty() || mediaIdList.isEmpty()) {
            Log.w(TAG, "findTracksByMediaIds: Original list or provided ID list is empty. Returning empty list.")
            return emptyList()
        }
        val musicMap = try {
            currentMusicList.associateBy {
                try {
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.id).toString()
                } catch (e: Exception) { null }
            }
        } catch (e: Exception) { emptyMap<String?, Music>() }
        @Suppress("UNCHECKED_CAST")
        val validMusicMap = musicMap.filterKeys { it != null } as Map<String, Music>
        if (validMusicMap.isEmpty() && currentMusicList.isNotEmpty() && mediaIdList.isNotEmpty()) {
            Log.w(TAG, "findTracksByMediaIds: Music map became empty after filtering null keys.")
        }
        val foundTracks = mediaIdList.mapNotNull { mediaId -> validMusicMap[mediaId] }
        Log.i(TAG, "findTracksByMediaIds: Found ${foundTracks.size} tracks for ${mediaIdList.size} provided IDs.")
        return foundTracks
    }

} // MainViewModel sinfi burada bitir

// ================= HİSSƏ 2 BİTDİ =================