// File: com/ruhidjavadoff/sadmusiqialar/viewmodel/RadioViewModel.kt
package com.ruhidjavadoff.sadmusiqialar.viewmodel

import android.app.Application // AndroidViewModel üçün
import android.content.ComponentName
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel // ViewModel -> AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util // Added Util import
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.ruhidjavadoff.sadmusiqialar.service.RadioService // Yeni MediaSessionService RadioService-imiz
import com.ruhidjavadoff.sadmusiqialar.ui.model.RadioStation // Sizin ui.model.RadioStation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await // controllerFuture.await() üçün
import kotlinx.coroutines.launch

// RadioViewModel üçün UI vəziyyəti (əvvəlki kimi)
data class RadioUiState(
    val stations: List<RadioStation> = emptyList(),
    val currentlyPlayingStation: RadioStation? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class RadioViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "RadioViewModel_MediaCtrl"

    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    // Fragment-ə RadioService-i başlatmaq və ifa əmrini göndərmək üçün SharedFlow
    // İndi RadioStation obyektini birbaşa ötürəcəyik
    private val _playbackCommandRequest = MutableSharedFlow<RadioStation>()
    val playbackCommandRequest: SharedFlow<RadioStation> = _playbackCommandRequest.asSharedFlow()

    private var mediaController: MediaController? = null
    private val sessionToken: SessionToken = SessionToken(
        getApplication(),
        ComponentName(getApplication(), RadioService::class.java)
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            Log.d(TAG, "[MC Listener] onIsPlayingChanged: $isPlaying")
            _uiState.update { it.copy(isPlaying = isPlaying) }
        }

        // Fixed version of onPlaybackStateChanged method for RadioViewModel

        override fun onPlaybackStateChanged(playbackState: Int) {
            val isLoadingUpdate = playbackState == Player.STATE_BUFFERING
            val stateString = when (playbackState) {
                Player.STATE_IDLE -> "STATE_IDLE"
                Player.STATE_BUFFERING -> "STATE_BUFFERING"
                Player.STATE_READY -> "STATE_READY"
                Player.STATE_ENDED -> "STATE_ENDED"
                else -> "UNKNOWN_STATE"
            }
            Log.d(TAG, "[MC Listener] onPlaybackStateChanged: $stateString, isLoading: $isLoadingUpdate")
            _uiState.update { it.copy(isLoading = isLoadingUpdate) }
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                // İfa bitdikdə və ya dayandıqda, UI-da da göstər
                _uiState.update { it.copy(isPlaying = false, isLoading = false) }
            }
            if (playbackState == Player.STATE_READY && mediaController?.playWhenReady == true) {
                _uiState.update { it.copy(isPlaying = true, isLoading = false) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val reasonString = when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "AUTO"
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> "PLAYLIST_CHANGED"
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "REPEAT"
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "SEEK"
                else -> "UNKNOWN"
            }
            Log.d(TAG, "[MC Listener] onMediaItemTransition: new mediaId=${mediaItem?.mediaId}, reason=$reasonString")
            if (mediaItem == null) {
                _uiState.update { it.copy(currentlyPlayingStation = null, isPlaying = false) } // Media yoxdursa, təmizlə
                return
            }
            // MediaItem-dən RadioStation məlumatlarını bərpa etmək (əgər mediaId stansiya ID-sidirsə)
            val stationId = mediaItem.mediaId
            val stationFromList = _uiState.value.stations.find { it.id == stationId }

            if (stationFromList != null) {
                _uiState.update { it.copy(currentlyPlayingStation = stationFromList) }
            } else {
                // Əgər stansiya bizim siyahımızda yoxdursa, metadata-dan adını götürək
                // Bu hal nadir olmalıdır, çünki ifanı biz öz siyahımızdan başlayırıq.
                val title = mediaItem.mediaMetadata.title?.toString() ?: stationId
                val artwork = mediaItem.mediaMetadata.artworkUri?.toString()
                // Təxmini RadioStation obyekti yaradaq (streamUrl bilinmir, amma lazım deyil)
                _uiState.update {
                    it.copy(
                        currentlyPlayingStation = RadioStation(
                            id = stationId,
                            name = title,
                            streamUrl = "", // Bu məlumatı metadata-dan almaq çətindir
                            thumbnailUrl = artwork
                        )
                    )
                }
                Log.w(TAG, "MediaItem transition to station not in local list. ID: $stationId, Title from metadata: $title")
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "[MC Listener] onPlayerError: ${error.message}", error)
            _uiState.update {
                it.copy(
                    errorMessage = error.message ?: "Naməlum pleyer xətası",
                    isPlaying = false,
                    isLoading = false
                )
            }
        }
    }

    init {
        loadRadioStations()
        initializeMediaController()
    }

    private fun initializeMediaController() {
        viewModelScope.launch {
            try {
                Log.d(TAG, "MediaController yaradılır...")
                val controllerFuture = MediaController.Builder(getApplication(), sessionToken).buildAsync()
                mediaController = controllerFuture.await() // Suspending call
                mediaController?.addListener(playerListener)
                Log.i(TAG, "MediaController uğurla qoşuldu: ${mediaController?.isConnected}")
                // Qoşulduqdan sonra ilkin vəziyyəti al
                updateStateFromController()
            } catch (e: Exception) {
                Log.e(TAG, "MediaController qoşulma xətası", e)
                _uiState.update { it.copy(errorMessage = "Radio xidmətinə qoşulmada problem: ${e.message}") }
            }
        }
    }

    private fun loadRadioStations() {
        val sampleStations = listOf(
            RadioStation(
                id = "soma_fm_groove_salad",
                name = "SomaFM Groove Salad (MP3)",
                streamUrl = "http://ice1.somafm.com/groovesalad-128-mp3",
                thumbnailUrl = "https://somafm.com/img/groovesalad120.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "capital_xtra_uk",
                name = "Capital XTRA UK (MP3)",
                streamUrl = "http://media-ice.musicradio.com/CapitalXTRANationalMP3",
                thumbnailUrl = "https://cdn-radiotime-logos.tunein.com/s24822t.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "Media FM",
                name = "media fm",
                streamUrl = "https://icecast.livetv.az/mediafm",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/1/43011.v12.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "Radio Enerji 101.1 FM",
                name = "101.1 FM",
                streamUrl = "https://icecast.livetv.az/antennfm",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/8/42988.v12.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "Asan Radio",
                name = "Asan Radio",
                streamUrl = "http://94.20.74.206:4448/stream1",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/0/43010.v4.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "Yurd FM",
                name = "Yurd FM",
                streamUrl = "https://icecast.livetv.az/yurdfm",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/7/121057.v3.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "106.3 FM",
                name = "106.3 FM",
                streamUrl = "https://audiostr.atv.az/106.3fm",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/4/44154.v8.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "AutoLife Azerbaijan",
                name = "az.autolifeazerbaijan",
                streamUrl = "https://radio.autoliferadio.com:8005/radio",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/7/43137.v14.png" // Nümunə şəkil
            ),
            RadioStation(
                id = "Radio TMB 100.5", // Bu ID unikal olmalıdır
                name = "Radio TMB 100.5 AZ",
                streamUrl = "https://s39.myradiostream.com/:5458/listen.mp3", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/0/78100.v21.png"
            ),
            RadioStation(
                id = "Chinese Music World",
                name = "Chinese Music World",
                streamUrl = "https://radio.chinesemusicworld.com/chinesemusic.ogg?_=1",
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/1/29301.v6.png" // Nümunə şəkil
            ),
                    RadioStation(
                    id = "Radio Liangyou Tongxing Channel", // Bu ID unikal olmalıdır
            name = "天父我来就近你 天韵",
            streamUrl = "https://ly729.out.airtime.pro/ly729_b", // HTTPS!
            thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/9/111919.v2.png"
        ),
            RadioStation(
                id = "891线上音乐台", // Bu ID unikal olmalıdır
                name = "李宇春 - 一百种热爱",
                streamUrl = "https://live.fm891.net/192k.aac", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/147542.v6.png"
            ),
            RadioStation(
                id = "政大之聲 FM88.7", // Bu ID unikal olmalıdır
                name = "政大之聲 FM88.7",
                streamUrl = "https://vnccuonair.nccu.edu.tw:8000/ade.taiwan.mp3", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/6/108566.v2.png"
            ),
            RadioStation(
                id = "Lav Radio", // Bu ID unikal olmalıdır
                name = "Lav Radio",
                streamUrl = "https://eu.stream4cast.com/proxy/lavradio/stream", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/0/42870.v13.png"
            ),

            RadioStation(
                id = "Taleemul Quran Radio", // Bu ID unikal olmalıdır
                name = "Taleemul Quran Radio",
                streamUrl = "https://radio.hewadict.com/proxy/quranradio?mp=/stream", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/72382.v9.png"
            ),
            RadioStation(
                id = "Radio Srood", // Bu ID unikal olmalıdır
                name = "Afgan",
                streamUrl = "https://stream.cloud.radiosrood.com:8000/live", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/4/83624.v9.png"
            ),
            RadioStation(
                id = "Первое радио", // Bu ID unikal olmalıdır
                name = "Rishon LeZiyyon, 89.1 MHz FM",
                streamUrl = "https://cdn.cybercdn.live/Pervoia/Audio/icecast.audio", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/8/72998.v14.png"
            ),
            RadioStation(
                id = "רדיו המזרח 106 FM", // Bu ID unikal olmalıdır
                name = "רדיו המזרח 106 FM",
                streamUrl = "https://a6.asurahosting.com:8150/radio.mp3", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/75342.v18.png"
            ),
            RadioStation(
                id = "Noshmim Mizrahit", // Bu ID unikal olmalıdır
                name = "Noshmim Mizrahit",
                streamUrl = "https://mzr.mediacast.co.il/mzradio", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/9/11389.v6.png"
            ),
            RadioStation(
                id = "Love", // Bu ID unikal olmalıdır
                name = "Love FM",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/LOVERADIO_MNL.mp3?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/0/22870.v9.png"
            ),
            RadioStation(
                id = "96.3 WRocK", // Bu ID unikal olmalıdır
                name = "96.3 WRocK",
                streamUrl = "https://air.doscast.com/proxy/wrockceb/;", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/7/23877.v6.png"
            ),
            RadioStation(
                id = "Energy", // Bu ID unikal olmalıdır
                name = "Energy",
                streamUrl = "https://ph-icecast.eradioportal.com:8000/energyfm_manila", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/4/23694.v6.png"

            ),
            RadioStation(
                id = "Barangay LS", // Bu ID unikal olmalıdır
                name = "Barangay LS",
                streamUrl = "https://www.gmanetwork.com/radio/streaming/dwls", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/23782.v3.png"
            ),
            RadioStation(
                id = "Japanimradio Fm", // Bu ID unikal olmalıdır
                name = "Japanimradio Fm",
                streamUrl = "https://stream4.vestaradio.com/JapanimradioFm", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/7/68447.v282.png"
            ),
            RadioStation(
                id = "Vocaloid Radio", // Bu ID unikal olmalıdır
                name = "Vocaloid Radio",
                streamUrl = "https://curiosity.shoutca.st:8019/stream", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/6/12926.v4.png"
            ),
            RadioStation(
                id = "Jazz Sakura - asia DREAM radio", // Bu ID unikal olmalıdır
                name = "Jazz Sakura - asia DREAM radio",
                streamUrl = "https://kathy.torontocast.com:3330/;", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/5/13165.v14.png"
            ),

            RadioStation(
                id = "Radio Olive 106.3", // Bu ID unikal olmalıdır
                name = "Radio Olive 106.3",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/OLIVE1063.mp3?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/3/111103.v8.png"
            ),
            RadioStation(
                id = "Rotana Tarab", // Bu ID unikal olmalıdır
                name = "Rotana Tarab",
                streamUrl = "http://82.212.85.196:8101/;", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/8/64028.v10.png"
            ),
            RadioStation(
                id = "Beat FM", // Bu ID unikal olmalıdır
                name = "Beat FM",
                streamUrl = "https://securestreams2.autopo.st:1242/live", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/0/43440.v4.png"
            ),
            RadioStation(
                id = "KSA Quran Makkah", // Bu ID unikal olmalıdır
                name = "KSA Quran Makkah",
                streamUrl = "http://mediaserver2.islamicity.com:8000/SaudiTVArabic", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/5/29935.v3.png"
            ),
            RadioStation(
                id = "Mix FM", // Bu ID unikal olmalıdır
                name = "Mix FM",
                streamUrl = "https://s1.voscast.com:11377/live.mp3", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/3/29663.v4.png"
            ),
            RadioStation(
                id = "Radio The Voice of Ummah", // Bu ID unikal olmalıdır
                name = "Radio The Voice of Ummah",
                streamUrl = "https://mediati.me/radio/8010/radio.mp3?1608014536", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/6/41366.v7.png"
            ),
            RadioStation(
                id = "BMC Radio", // Bu ID unikal olmalıdır
                name = "BMC Radio",
                streamUrl = "https://eu8.fastcast4u.com/proxy/rjrejin?mp=/1", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/4/124734.v7.png"
            ),
            RadioStation(
                id = "Aspan FM", // Bu ID unikal olmalıdır
                name = "Aspan FM",
                streamUrl = "http://77.240.38.228:8000/aspanfm", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/4/132074.v5.png"
            ),
            RadioStation(
                id = "Қазақ радиосы", // Bu ID unikal olmalıdır
                name = "Қазақ радиосы",
                streamUrl = "https://radio-streams.kaztrk.kz/qazradio/qazradio/icecast.audio", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/30712.v6.png"
            ),
            RadioStation(
                id = "Радио Дача", // Bu ID unikal olmalıdır
                name = "Радио Дача",
                streamUrl = "https://stream.gakku.kz:8443/dacha", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/1/80021.v4.png"
            ),
            RadioStation(
                id = "Радио NS - Национальная Сеть", // Bu ID unikal olmalıdır
                name = "Радио NS - Национальная Сеть",
                streamUrl = "https://icecast.ns.kz/radions", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/392.v11.png"
            ),
            RadioStation(
                id = "Авторадио", // Bu ID unikal olmalıdır
                name = "Авторадио",
                streamUrl = "http://178.88.167.62:8080/AVTORADIO_192", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/1/391.v7.png"
            ),
            RadioStation(
                id = "90s Eurodance", // Bu ID unikal olmalıdır
                name = "Авторадио",
                streamUrl = "https://myradio24.org/5967", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/9/9879.v5.png"
            ),
            RadioStation(
                id = "Радио Астана", // Bu ID unikal olmalıdır
                name = "Радио Астана",
                streamUrl = "https://radio-streams.kaztrk.kz/astana/astana/icecast.audio", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/5/30715.v6.png"
            ),
            RadioStation(
                id = "Class 95 FM", // Bu ID unikal olmalıdır
                name = "Class 95 FM",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/CLASS95AAC_SC?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/3/15173.v17.png"
            ),
            RadioStation(
                id = "987 FM", // Bu ID unikal olmalıdır
                name = "987 FM",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/987FMAAC.aac?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/2/15212.v10.png"
            ),
            RadioStation(
                id = "GOLD 905", // Bu ID unikal olmalıdır
                name = "GOLD 905",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/GOLD905AAC.aac?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/7/15177.v11.png"
            ),
            RadioStation(
                id = "Symphony 924", // Bu ID unikal olmalıdır
                name = "Symphony 924",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/SYMPHONY924AAC.aac?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/5/15255.v10.png"
            ),
            RadioStation(
                id = "96.3好FM", // Bu ID unikal olmalıdır
                name = "96.3好FM",
                streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/HAO_963AAC.aac?dist=onlineradiobox", // HTTPS!
                thumbnailUrl = "https://cdn.onlineradiobox.com/img/l/5/66455.v15.png"
            ),
        )
        _uiState.update { it.copy(stations = sampleStations) }
        Log.d(TAG, "Nümunə radio stansiyaları yükləndi: ${sampleStations.size}")
    }

    private fun updateStateFromController() {
        mediaController?.let { controller ->
            val currentMediaItem = controller.currentMediaItem
            val stationId = currentMediaItem?.mediaId
            val stationFromList = _uiState.value.stations.find { it.id == stationId }

            _uiState.update {
                it.copy(
                    isPlaying = controller.isPlaying,
                    isLoading = controller.playbackState == Player.STATE_BUFFERING,
                    currentlyPlayingStation = stationFromList ?: if (currentMediaItem != null) {
                        // Siyahıda olmayan stansiya üçün metadata-dan məlumat yığmaq
                        RadioStation(
                            id = stationId ?: "unknown_id",
                            name = currentMediaItem.mediaMetadata.title?.toString() ?: "Unknown Station",
                            streamUrl = currentMediaItem.requestMetadata.mediaUri?.toString() ?: "",
                            thumbnailUrl = currentMediaItem.mediaMetadata.artworkUri?.toString()
                            // broadcaster və genre kimi sahələr də metadata-dan alına bilər
                        )
                    } else {
                        null
                    },
                    errorMessage = null // İlkin vəziyyətdə xəta yoxdur
                )
            }
            Log.d(TAG, "UI State updated from MediaController: isPlaying=${controller.isPlaying}, currentMediaId=$stationId")
        } ?: Log.w(TAG, "updateStateFromController: MediaController null-dur.")
    }

    fun playRadioStation(station: RadioStation) {
        Log.d(TAG, "playRadioStation çağırıldı: ${station.name}")
        // Fragment-ə Intent göndərmək üçün komanda emit et
        viewModelScope.launch {
            _playbackCommandRequest.emit(station)
        }
        // Optimistik UI yeniləməsi (Fragment intenti göndərib servis başlayana qədər)
        // Ancaq bu, servisdən gələn real vəziyyətlə ziddiyyət təşkil edə bilər.
        // Ən yaxşısı MediaController.Listener-dən gələn vəziyyətlərə güvənməkdir.
        // _uiState.update {
        //     it.copy(
        //         currentlyPlayingStation = station,
        //         // isPlaying və isLoading MediaController.Listener tərəfindən yenilənəcək
        //         isLoading = true, // İfa tələbi göndərildiyi üçün yüklənmə gözlənilir
        //         errorMessage = null
        //     )
        // }
    }

    fun togglePlayPause() {
        mediaController?.let { controller ->
            if (controller.isPlaying) {
                Log.d(TAG, "Toggle: Pausing radio via MediaController")
                controller.pause()
            } else {
                // Əgər hazırda bir element varsa (pauzada və ya bitibsə) və ya növbədə element varsa, onu ifa et
                if (controller.playbackState == Player.STATE_ENDED && controller.currentMediaItem != null) {
                    Log.d(TAG, "Toggle: Seeking to default and playing (was ended)")
                    controller.seekToDefaultPosition()
                    controller.play()
                } else if (controller.currentMediaItem != null) { // Pauzada və ya IDLE amma media item var
                    Log.d(TAG, "Toggle: Playing/Resuming radio via MediaController (current item exists)")
                    controller.play()
                } else {
                    // Heç bir cari element yoxdursa, siyahıdan ilkini ifa etməyə cəhd et
                    // Bu, playRadioStation -> _playbackCommandRequest -> Fragment -> Service Intent axınını başladacaq
                    _uiState.value.stations.firstOrNull()?.let {
                        Log.d(TAG, "Toggle: No current item, playing first from list.")
                        playRadioStation(it)
                    } ?: Log.w(TAG, "Toggle: No station to play.")
                }
            }
        } ?: Log.w(TAG, "togglePlayPause: MediaController null-dur.")
    }

    fun stopRadio() {
        Log.d(TAG, "stopRadio çağırıldı via MediaController")
        // Bu, yalnız ifanı dayandıracaq. Servisi tamamilə dayandırmaq üçün
        // Fragment-dən xüsusi bir Intent (məsələn, ACTION_STOP_SERVICE) göndərmək lazımdır.
        mediaController?.stop() // Bu, MediaSession.Callback.onStop() metodunu çağıracaq
        // Bizim RadioSessionCallback.onStop() metodu yalnız exoPlayer.stop() və clearMediaItems() edir.
        // Servisi tam dayandırmaq üçün Fragment-in ACTION_CUSTOM_STOP_SERVICE göndərməsi daha yaxşıdır.
        // Alternativ: mediaController?.sendCustomCommand("STOP_SERVICE_ACTION", Bundle.EMPTY)
        // və servisdə bu əmri idarə etmək.
        // _uiState.update { it.copy(currentlyPlayingStation = null, isPlaying = false, isLoading = false) }
        // Yuxarıdakı sətirə ehtiyac yoxdur, çünki Player.Listener yeniləməni edəcək.
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        mediaController?.release() // MediaController-u release et
        mediaController = null
        Log.d(TAG, "onCleared: RadioViewModel (MediaController) destroyed and controller released.")
    }
}