package com.ruhidjavadoff.sadmusiqialar.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ruhidjavadoff.sadmusiqialar.data.model.AudioResult
import com.ruhidjavadoff.sadmusiqialar.repository.OpenverseRepository
import com.ruhidjavadoff.sadmusiqialar.repository.ResultWrapper
import com.ruhidjavadoff.sadmusiqialar.service.OnlineAudioService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow // YENİ İMPORT
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow // YENİ İMPORT
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow // YENİ İMPORT
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class PodcastsViewModel : ViewModel() {
    private val repository = OpenverseRepository()
    private val TAG = "PodcastsViewModelLog"

    // Fragment-ə xidməti başlatmaq üçün komanda göndərmək üçün SharedFlow
    private val _playbackCommandRequest = MutableSharedFlow<AudioResult>()
    val playbackCommandRequest: SharedFlow<AudioResult> = _playbackCommandRequest.asSharedFlow()

    private val _podcastsState = MutableStateFlow<ResultWrapper<List<AudioResult>>>(ResultWrapper.Loading)
    val podcastsState: StateFlow<ResultWrapper<List<AudioResult>>> = _podcastsState.asStateFlow()

    private val _currentPage = MutableStateFlow(1)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _canLoadMore = MutableStateFlow(true)
    val canLoadMore: StateFlow<Boolean> = _canLoadMore.asStateFlow()

    private val _totalPageCount = MutableStateFlow(1)
    val totalPageCount: StateFlow<Int> = _totalPageCount.asStateFlow()

    private val _currentSearchQuery = MutableStateFlow("all")
    val currentSearchQuery: StateFlow<String> = _currentSearchQuery.asStateFlow()

    private val _availableSources = MutableStateFlow<List<String>>(emptyList())
    val availableSources: StateFlow<List<String>> = _availableSources.asStateFlow()

    private val _selectedSourceFilter = MutableStateFlow<String?>("all")
    val selectedSourceFilter: StateFlow<String?> = _selectedSourceFilter.asStateFlow()

    private val _currentlyPlayingOnlineItem = MutableStateFlow<AudioResult?>(null)
    val currentlyPlayingOnlineItem: StateFlow<AudioResult?> = _currentlyPlayingOnlineItem.asStateFlow()

    private val _isOnlinePlayerPlaying = MutableStateFlow(false)
    val isOnlinePlayerPlaying: StateFlow<Boolean> = _isOnlinePlayerPlaying.asStateFlow()

    private val _onlinePlayerPosition = MutableStateFlow(0L)
    val onlinePlayerPosition: StateFlow<Long> = _onlinePlayerPosition.asStateFlow()

    private val _onlinePlayerDuration = MutableStateFlow(0L)
    val onlinePlayerDuration: StateFlow<Long> = _onlinePlayerDuration.asStateFlow()

    private val _onlinePlayerError = MutableStateFlow<String?>(null)
    val onlinePlayerError: StateFlow<String?> = _onlinePlayerError.asStateFlow()

    private var onlineAudioService: OnlineAudioService? = null
    private var servicePlaybackStateJob: Job? = null
    private var servicePositionJob: Job? = null
    private var serviceDurationJob: Job? = null
    private var serviceErrorJob: Job? = null
    private var serviceCurrentItemJob: Job? = null

    private val defaultLicenses: String? = "cc0,pdm,by,by-sa,by-nc,by-nd,by-nc-sa,by-nc-nd"
    private val defaultLicenseType: String? = null
    private val defaultCategory: String? = null

    init {
        fetchPodcasts(
            query = _currentSearchQuery.value,
            page = _currentPage.value,
            source = if (_selectedSourceFilter.value == "all") null else _selectedSourceFilter.value,
            category = defaultCategory,
            licenses = defaultLicenses,
            licenseTypeForAPI = defaultLicenseType,
            isInitialSearch = true
        )
    }

    fun setOnlineAudioService(service: OnlineAudioService?) {
        Log.d(TAG, "setOnlineAudioService: service instance ${if (service != null) "set" else "cleared"}")
        onlineAudioService = service
        if (service != null) {
            observeServiceStates()
            // Servis bağlandıqda vəziyyəti sinxronizasiya et
            _isOnlinePlayerPlaying.value = service.isPlaying.value
            _onlinePlayerPosition.value = service.currentPositionMs.value
            _onlinePlayerDuration.value = service.durationMs.value
            // Hazırda oxunan elementi servisdən alaraq yenilə
            service.currentPlayingMediaId.value?.let { mediaId ->
                (_podcastsState.value as? ResultWrapper.Success)?.value?.find { it.id == mediaId }?.let {
                    _currentlyPlayingOnlineItem.value = it
                }
            } ?: run {
                // Əgər servisdə mediaId yoxdursa, ViewModel-də də null et
                if (_currentlyPlayingOnlineItem.value != null) { // Yalnız dəyişiklik varsa
                    _currentlyPlayingOnlineItem.value = null
                }
            }
        } else {
            cancelServiceObservers()
        }
    }

    private fun observeServiceStates() {
        cancelServiceObservers()
        onlineAudioService?.let { service ->
            servicePlaybackStateJob = viewModelScope.launch {
                service.isPlaying.collectLatest { playing ->
                    _isOnlinePlayerPlaying.value = playing
                }
            }
            servicePositionJob = viewModelScope.launch {
                service.currentPositionMs.collectLatest { position ->
                    _onlinePlayerPosition.value = position
                }
            }
            serviceDurationJob = viewModelScope.launch {
                service.durationMs.collectLatest { duration ->
                    _onlinePlayerDuration.value = duration
                }
            }
            serviceErrorJob = viewModelScope.launch {
                service.playerError.collectLatest { error ->
                    _onlinePlayerError.value = error?.message // Və ya error obyektini tam ötürə bilərsiniz
                }
            }
            serviceCurrentItemJob = viewModelScope.launch {
                service.currentPlayingMediaId.collectLatest { mediaId ->
                    if (mediaId != _currentlyPlayingOnlineItem.value?.id) {
                        // mediaId null olsa belə _currentlyPlayingOnlineItem-i null etmək üçün
                        _currentlyPlayingOnlineItem.value = mediaId?.let { mId ->
                            // Əgər podcast siyahısı yüklənibsə, oradan tap
                            (_podcastsState.value as? ResultWrapper.Success)?.value?.find { it.id == mId }
                            // Əgər tapılmasa və ya siyahı hələ yoxdursa, amma əvvəlki elementin ID-si eynidirsə, onu saxla
                            // Bu məntiq bir az qarışıq ola bilər, əsas odur ki, servisdən gələn ID ilə sinxron olsun.
                            // Ən sadəsi:
                            // (_podcastsState.value as? ResultWrapper.Success)?.value?.find { it.id == mId }
                            // Ancaq bu halda əgər element siyahıda yoxdursa (məs. dərin linklə açılıbsa) null olacaq.
                            // Problem yoxdur, çünki UI onsuz da _currentlyPlayingOnlineItem-a görə yenilənəcək
                        }
                    }
                    // Yuxarıdakı if şərti artıq bunu edir, amma daha dəqiq olmaq üçün:
                    val newItem = mediaId?.let { mId ->
                        (_podcastsState.value as? ResultWrapper.Success)?.value?.find { it.id == mId }
                    }
                    if (_currentlyPlayingOnlineItem.value?.id != newItem?.id) {
                        _currentlyPlayingOnlineItem.value = newItem
                        Log.d(TAG, "Updated currentlyPlayingOnlineItem from service to: ${newItem?.title}")
                    }
                }
            }
        }
    }

    private fun cancelServiceObservers() {
        servicePlaybackStateJob?.cancel()
        servicePositionJob?.cancel()
        serviceDurationJob?.cancel()
        serviceErrorJob?.cancel()
        serviceCurrentItemJob?.cancel()
    }

    fun searchInitialPodcasts(query: String) {
        Log.d(TAG, "searchInitialPodcasts çağırıldı: query='$query', selectedSource='${_selectedSourceFilter.value}'")
        _currentSearchQuery.value = query
        _currentPage.value = 1
        _canLoadMore.value = true // İlkin axtarışda həmişə daha çox yükləmə ehtimalı var
        fetchPodcasts(
            query = query,
            page = _currentPage.value,
            source = if (_selectedSourceFilter.value == "all") null else _selectedSourceFilter.value,
            category = defaultCategory,
            licenses = defaultLicenses,
            licenseTypeForAPI = defaultLicenseType,
            isInitialSearch = true
        )
    }

    fun loadMorePodcasts() {
        if (_isLoadingMore.value || !_canLoadMore.value) {
            Log.d(TAG, "loadMorePodcasts: Yükləməyə ehtiyac yoxdur (isLoadingMore=${_isLoadingMore.value}, canLoadMore=${_canLoadMore.value})")
            return
        }
        _isLoadingMore.value = true
        val nextPage = _currentPage.value + 1
        Log.d(TAG, "loadMorePodcasts: Növbəti səhifə ($nextPage) üçün sorğu göndərilir. Sorğu: '${_currentSearchQuery.value}', Mənbə: '${_selectedSourceFilter.value}'")
        fetchPodcasts(
            query = _currentSearchQuery.value,
            page = nextPage,
            source = if (_selectedSourceFilter.value == "all") null else _selectedSourceFilter.value,
            category = defaultCategory,
            licenses = defaultLicenses,
            licenseTypeForAPI = defaultLicenseType,
            isLoadMore = true
        )
    }

    fun setSelectedSourceFilter(source: String?) {
        val newSource = if (source == "all" || source.isNullOrEmpty()) "all" else source
        if (_selectedSourceFilter.value != newSource) {
            Log.d(TAG, "setSelectedSourceFilter: Yeni mənbə filteri təyin edildi - '$newSource'")
            _selectedSourceFilter.value = newSource
            searchInitialPodcasts(_currentSearchQuery.value) // Yeni filterlə ilkin axtarış et
        }
    }

    private fun fetchPodcasts(
        query: String,
        page: Int,
        licenses: String?,
        licenseTypeForAPI: String?,
        category: String?,
        source: String?,
        isLoadMore: Boolean = false,
        isInitialSearch: Boolean = !isLoadMore // isInitialSearch isLoadMore-un əksidir
    ) {
        viewModelScope.launch {
            if (isInitialSearch) {
                _podcastsState.value = ResultWrapper.Loading // Yalnız ilkin axtarışda Loading göstər
            }
            Log.d(TAG, "fetchPodcasts: Sorğu göndərilir - query: '$query', page: $page, source: '$source', isLoadMore: $isLoadMore, isInitialSearch: $isInitialSearch")

            // Repository-dən nəticəni al
            val result = repository.searchPodcasts(
                query = query,
                page = page,
                licenses = licenses,
                licenseTypeForAPI = licenseTypeForAPI,
                category = category,
                source = source
            )

            when (result) {
                is ResultWrapper.Success -> {
                    val responseData = result.value
                    val newPodcasts = responseData.results

                    _totalPageCount.value = responseData.pageCount
                    _canLoadMore.value = page < responseData.pageCount && responseData.results.isNotEmpty() // Əgər son səhifədə nəticə yoxdursa, canLoadMore false olmalıdır
                    _currentPage.value = page

                    Log.d(TAG, "fetchPodcasts: Uğurlu cavab. ${newPodcasts.size} podcast alındı. CurrentPage: $page, TotalPages: ${responseData.pageCount}, CanLoadMore: ${_canLoadMore.value}")

                    // Mənbələri yalnız ilkin yükləmədə və ya filter dəyişdikdə yenilə
                    if (isInitialSearch) { // `!isLoadMore` əvəzinə
                        val sources = responseData.results.mapNotNull { it.source }.distinct().sorted()
                        if (sources.isNotEmpty() || _availableSources.value.size > 1) { // Yalnız dəyişiklik varsa və ya ilk dəfədirsə
                            _availableSources.value = listOf("all") + sources
                        }
                        Log.d(TAG, "Mövcud mənbələr yeniləndi: ${_availableSources.value}")
                    }

                    if (isLoadMore) {
                        val currentList = (_podcastsState.value as? ResultWrapper.Success)?.value ?: emptyList()
                        _podcastsState.value = ResultWrapper.Success(currentList + newPodcasts)
                    } else { // isInitialSearch
                        _podcastsState.value = ResultWrapper.Success(newPodcasts)
                        if (newPodcasts.isEmpty() && page == 1) {
                            Log.d(TAG, "fetchPodcasts: İlkin axtarış üçün nəticə tapılmadı.")
                            // Burada _availableSources-i boşaltmaq da olar, əgər heç nə tapılmayıbsa
                            // _availableSources.value = listOf("all")
                        }
                    }
                }
                is ResultWrapper.Error -> {
                    Log.e(TAG, "fetchPodcasts: Xəta baş verdi - ${result.message}")
                    if (isInitialSearch) { // `!isLoadMore` əvəzinə
                        _podcastsState.value = ResultWrapper.Error(result.message, result.errorCode)
                    } else { // Load more zamanı xəta olarsa, UI-da mesaj göstərməyə bilərsiniz, amma log-a yazın
                        Log.w(TAG, "fetchPodcasts: 'Load more' zamanı xəta: ${result.message}")
                        // İstifadəçiyə xəbərdarlıq etmək üçün Toast və ya Snackbar göstərmək olar
                    }
                    _canLoadMore.value = false // Xəta baş verərsə, daha çox yükləməni dayandır
                }
                is ResultWrapper.Loading -> {
                    // Bu vəziyyət artıq yuxarıda isInitialSearch ilə idarə olunur
                    Log.d(TAG, "fetchPodcasts: Yüklənmə vəziyyəti (repository-dən) - bu blok adətən istifadə edilmir, çünki yuxarıda Loading təyin edilir.")
                }
            }
            if (isLoadMore) _isLoadingMore.value = false // Yükləmə bitdikdə isLoadingMore-u false et
        }
    }

    // *** playOnlineItem METODU DƏYİŞDİRİLDİ ***
    fun playOnlineItem(item: AudioResult) {
        Log.d(TAG, "playOnlineItem: Emitting playback command for '${item.title}', URL: ${item.audioUrl}")
        viewModelScope.launch {
            _playbackCommandRequest.emit(item)
        }
        // Artıq burada _currentlyPlayingOnlineItem.value = item və ya onlineAudioService?.playAudio(...) çağırmırıq.
        // Bu məntiq Fragment-dən xidmətin başladılması və xidmətin öz state axınları ilə idarə olunacaq.
    }

    fun togglePlayPauseOnlinePlayer() {
        // Əgər heç nə oxunmursa və ya seçilməyibsə, bir şey etmə (və ya son oxunanı davam etdir?)
        if (_currentlyPlayingOnlineItem.value == null && onlineAudioService?.isPlaying?.value == false && onlineAudioService?.currentPlayingMediaId?.value == null) {
            Log.w(TAG, "togglePlayPauseOnlinePlayer: Hal-hazırda oxunan və ya seçilmiş element yoxdur.")
            // Bəlkə də sonuncu seçilmiş elementi yenidən oxutmaq üçün playOnlineItem çağırıla bilər?
            // (_currentlyPlayingOnlineItem.value ?: sonSecilmisItemBawqaYerden)?.let { playOnlineItem(it) }
            return
        }

        onlineAudioService?.let { service ->
            if (service.isPlaying.value) {
                service.pauseAudio()
            } else {
                // Əgər servisdə hazırda bir media ID varsa (pauza edilibsə), onu davam etdir
                if (service.currentPlayingMediaId.value != null) {
                    service.resumeAudio()
                }
                // Əks halda (məsələn, mahnı bitib və ya dayandırılıb), seçilmiş elementi oxut
                // (Bu, playOnlineItem vasitəsilə xidmətin yenidən başladılmasını təmin edəcək)
                else {
                    _currentlyPlayingOnlineItem.value?.let { currentItem ->
                        Log.d(TAG, "togglePlayPauseOnlinePlayer: Resuming by emitting command for ${currentItem.title}")
                        playOnlineItem(currentItem) // Bu, xidməti ACTION_START_PLAYBACK ilə başladacaq
                    } ?: Log.w(TAG, "togglePlayPauseOnlinePlayer: No current item to play for resume/play.")
                }
            }
        } ?: Log.e(TAG, "togglePlayPauseOnlinePlayer: OnlineAudioService null-dur. Element oxutmaq üçün playOnlineItem istifadə edin.")
    }


    fun rewindOnlinePlayer(millis: Long) {
        if (_currentlyPlayingOnlineItem.value == null) return
        onlineAudioService?.rewind(millis)
            ?: Log.e(TAG, "rewindOnlinePlayer: OnlineAudioService null-dur.")
    }

    fun forwardOnlinePlayer(millis: Long) {
        if (_currentlyPlayingOnlineItem.value == null) return
        onlineAudioService?.forward(millis)
            ?: Log.e(TAG, "forwardOnlinePlayer: OnlineAudioService null-dur.")
    }

    fun seekOnlinePlayer(positionMs: Long) {
        if (_currentlyPlayingOnlineItem.value == null) return
        onlineAudioService?.seekTo(positionMs)
            ?: Log.e(TAG, "seekOnlinePlayer: OnlineAudioService null-dur.")
    }

    fun stopOnlinePlayer() {
        Log.d(TAG, "stopOnlinePlayer called from ViewModel")
        onlineAudioService?.stopPlayback() // Bu, servisdə _isPlaying, _currentPlayingMediaId və s. axınları yeniləməlidir
        // ViewModel-in özündəki axınlar onsuz da servisdən gələn məlumatlarla yenilənir (observeServiceStates).
        // Ona görə burada əlavə olaraq _currentlyPlayingOnlineItem.value = null və s. etməyə ehtiyac yoxdur,
        // çünki observeServiceStates bunu sinxronlaşdıracaq.
        // Amma əgər servisdən ayrılma dərhal baş vermirsə və UI-ın dərhal reaksiya verməsini istəyirsinizsə,
        // müvəqqəti olaraq burada da null edə bilərsiniz, amma bu, "single source of truth" prinsipinə zidd ola bilər.
        // Ən yaxşısı servisdəki axınların dərhal yenilənməsinə güvənməkdir.
    }

    fun pauseOnlinePlayerUpdate() { // SeekBar istifadəçisi tərəfindən toxunulduqda
        Log.d(TAG, "pauseOnlinePlayerUpdate (SeekBar toxunuldu)")
        // Əgər lazımdırsa, burada servisdən gələn mövqe yeniləmələrini müvəqqəti dayandırmaq üçün bir flag təyin edə bilərsiniz.
        // Amma adətən buna ehtiyac olmur, çünki Fragment-də onProgressChanged-də fromUser yoxlanılır.
    }
    fun resumeOnlinePlayerUpdate() { // SeekBar istifadəçisi tərəfindən buraxıldıqda
        Log.d(TAG, "resumeOnlinePlayerUpdate (SeekBar buraxıldı)")
        // Yuxarıdakı flag-i (əgər varsa) geri qaytarın.
    }

    override fun onCleared() {
        super.onCleared()
        cancelServiceObservers()
        Log.d(TAG, "onCleared: ViewModel destroyed.")
    }
}