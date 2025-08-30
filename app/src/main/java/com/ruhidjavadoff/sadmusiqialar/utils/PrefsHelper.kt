package com.ruhidjavadoff.sadmusiqialar.utils

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.SortOrder
import java.util.*
// YENİ: PreferenceManager importu əgər birbaşa istifadə olunacaqsa (adətən Context vasitəsilə alınır)
// import androidx.preference.PreferenceManager // Bu import adətən lazım deyil, çünki context.getSharedPreferences istifadə edirik

object PrefsHelper {

    private const val PREFS_NAME = "app_settings"
    private const val TAG = "PrefsHelperLogs"

    // === Açar Sözlər (Keys) ===
    const val KEY_THEME_MODE = "theme_mode"
    const val KEY_SELECTED_BACKGROUND_PATH = "selected_background_path"
    const val KEY_USER_ADDED_BACKGROUND_PATHS = "user_added_background_paths"
    const val KEY_SORT_ORDER_NAME = "sort_order_name"

    private const val KEY_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
    private const val KEY_PLAY_WITH_OTHERS = "play_with_others"
    private const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
    private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
    private const val KEY_FAVORITE_SONG_IDS = "favorite_song_ids"
    private const val KEY_SELECTED_LANGUAGE = "selected_language"

    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val KEY_SHUFFLE_MODE = "shuffle_mode"
    private const val KEY_LAST_TRACK_MEDIA_ID = "last_track_media_id"
    private const val KEY_LAST_TRACK_POSITION = "last_track_position"
    private const val KEY_LAST_QUEUE_MEDIA_IDS = "last_queue_media_ids"
    private const val KEY_LAST_QUEUE_INDEX = "last_queue_index"

    private const val KEY_WIDGET_TRACK_TITLE = "widget_track_title"
    private const val KEY_WIDGET_ARTIST_NAME = "widget_artist_name"
    private const val KEY_WIDGET_ALBUM_ART_URI = "widget_album_art_uri"
    private const val KEY_WIDGET_IS_PLAYING = "widget_is_playing"

    private const val QUEUE_ID_DELIMITER = "|||"
    private const val KEY_BACKGROUND_BLUR_RADIUS = "background_blur_radius"

    // YENİ ƏLAVƏ EDİLMİŞ AÇAR SÖZ (ALBOM ŞƏKLİ GÖRÜNÜŞÜ ÜÇÜN)
    private const val KEY_SHOW_ALBUM_ART_IN_LIST = "show_album_art_in_list"

    // Tema Sabitləri
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val THEME_BLUE = "blue"
    const val THEME_GREEN = "green"
    const val THEME_PINK = "pink"
    const val THEME_PURPLE = "purple"
    const val THEME_ORANGE = "orange"
    const val THEME_RED = "red"

    // YENİ TEMA SABİTLƏRİ
    const val THEME_COSMIC_NIGHT_DARK = "cosmic_night_dark"
    const val THEME_MORNING_FOG_LIGHT = "morning_fog_light"
    const val THEME_GREEN_HARMONY_LIGHT = "green_harmony_light"
    const val THEME_GREEN_HARMONY_DARK = "green_harmony_dark"
    const val THEME_GOLDEN_DAWN_LIGHT = "golden_dawn_light"
    const val THEME_DEEP_WATERS_DARK = "deep_waters_dark"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // ========================================================
    // ========== GENERIC STRING PUT/GET METODLARI ==========
    // ========================================================
    fun putString(context: Context, key: String, value: String?) {
        Log.d(TAG, "PrefsHelper: Putting string -> key='$key', value='$value'")
        getPrefs(context).edit().putString(key, value).apply()
    }

    fun getString(context: Context, key: String, defaultValue: String? = null): String? {
        val value = getPrefs(context).getString(key, defaultValue)
        Log.d(TAG, "PrefsHelper: Getting string -> key='$key', value='$value', defaultValue='$defaultValue'")
        return value
    }
    // ========================================================
    // ========== ARXA FON BULURLUĞU ==========
    // ========================================================
    fun saveBackgroundBlurRadius(context: Context, radius: Int) {
        Log.d(TAG, "PrefsHelper: Saving background blur radius -> radius=$radius")
        getPrefs(context).edit().putInt(KEY_BACKGROUND_BLUR_RADIUS, radius.coerceIn(0, 25)).apply()
    }

    fun getBackgroundBlurRadius(context: Context): Int {
        val radius = getPrefs(context).getInt(KEY_BACKGROUND_BLUR_RADIUS, 0)
        Log.d(TAG, "PrefsHelper: Getting background blur radius -> radius=$radius")
        return radius
    }

    // ========================================================
    // ========== ALBOM ŞƏKLİ GÖRÜNÜŞÜ AYARI (YENİ BÖLMƏ) ==========
    // ========================================================
    /**
     * Musiqi siyahısında albom şəkillərinin göstərilməsi ayarını yadda saxlayır.
     * @param context Context
     * @param show True - göstərilsin, False - gizlədilsin.
     */
    fun saveShowAlbumArtInList(context: Context, show: Boolean) {
        Log.d(TAG, "PrefsHelper: Saving show album art in list -> show=$show")
        getPrefs(context).edit().putBoolean(KEY_SHOW_ALBUM_ART_IN_LIST, show).apply()
    }

    /**
     * Musiqi siyahısında albom şəkillərinin göstərilməsi ayarını qaytarır.
     * @param context Context
     * @return True - göstərilsin, False - gizlədilsin. Standart dəyər true.
     */
    fun getShowAlbumArtInList(context: Context): Boolean {
        val show = getPrefs(context).getBoolean(KEY_SHOW_ALBUM_ART_IN_LIST, true) // Standart olaraq göstərilsin
        Log.d(TAG, "PrefsHelper: Getting show album art in list -> show=$show")
        return show
    }
    // ========================================================

    // ===========================================
    // ========== Tema ilə bağlı funksiyalar ==========
    // ===========================================
    fun saveThemeMode(context: Context, modeValue: String) {
        Log.d(TAG, "Saving theme mode: $modeValue")
        putString(context, KEY_THEME_MODE, modeValue)
    }

    fun getThemeMode(context: Context): String {
        return getString(context, KEY_THEME_MODE, THEME_SYSTEM) ?: THEME_SYSTEM
    }

    fun getNightMode(themeValue: String): Int {
        return when (themeValue) {
            THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            THEME_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            // Mövcud rəngli temalarınızın hamısı açıq rejimdə idi (BaseAccentLight-dan törəmişdi)
            THEME_BLUE, THEME_GREEN, THEME_PINK, THEME_PURPLE, THEME_ORANGE, THEME_RED -> AppCompatDelegate.MODE_NIGHT_NO

            // YENİ TEMALAR ÜÇÜN
            THEME_COSMIC_NIGHT_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            THEME_MORNING_FOG_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_GREEN_HARMONY_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_GREEN_HARMONY_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            THEME_GOLDEN_DAWN_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            THEME_DEEP_WATERS_DARK -> AppCompatDelegate.MODE_NIGHT_YES

            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    }

    @StyleRes
    fun getThemeResId(themeValue: String): Int {
        return when (themeValue) {
            THEME_LIGHT, THEME_DARK, THEME_SYSTEM -> R.style.AppTheme // Standart AppTheme
            THEME_BLUE -> R.style.AppTheme_Blue
            THEME_GREEN -> R.style.AppTheme_Green
            THEME_PINK -> R.style.AppTheme_Pink
            THEME_PURPLE -> R.style.AppTheme_Purple
            THEME_ORANGE -> R.style.AppTheme_Orange
            THEME_RED -> R.style.AppTheme_Red

            // YENİ TEMALAR ÜÇÜN (themes.xml-də bu adlarla stil yaratmalısınız)
            THEME_COSMIC_NIGHT_DARK -> R.style.AppTheme_CosmicNightDark
            THEME_MORNING_FOG_LIGHT -> R.style.AppTheme_MorningFogLight
            THEME_GREEN_HARMONY_LIGHT -> R.style.AppTheme_GreenHarmonyLight
            THEME_GREEN_HARMONY_DARK -> R.style.AppTheme_GreenHarmonyDark
            THEME_GOLDEN_DAWN_LIGHT -> R.style.AppTheme_GoldenDawnLight
            THEME_DEEP_WATERS_DARK -> R.style.AppTheme_DeepWatersDark

            else -> R.style.AppTheme // Bilinməyən dəyər üçün standart tema
        }
    }

    fun getThemeStatusString(context: Context, themeValue: String): String {
        // DİQQƏT: Aşağıdakı R.string.theme_entry_... dəyərlərini strings.xml faylınıza əlavə etməlisiniz!
        return when (themeValue) {
            THEME_LIGHT -> context.getString(R.string.theme_entry_light)
            THEME_DARK -> context.getString(R.string.theme_entry_dark)
            THEME_BLUE -> context.getString(R.string.theme_entry_blue)
            THEME_GREEN -> context.getString(R.string.theme_entry_green)
            THEME_PINK -> context.getString(R.string.theme_entry_pink)
            THEME_PURPLE -> context.getString(R.string.theme_entry_purple)
            THEME_ORANGE -> context.getString(R.string.theme_entry_orange)
            THEME_RED -> context.getString(R.string.theme_entry_red)
            THEME_SYSTEM -> context.getString(R.string.theme_entry_system)

            // YENİ TEMALAR ÜÇÜN (strings.xml-ə əlavə edin)
            THEME_COSMIC_NIGHT_DARK -> context.getString(R.string.theme_entry_cosmic_night_dark)
            THEME_MORNING_FOG_LIGHT -> context.getString(R.string.theme_entry_morning_fog_light)
            THEME_GREEN_HARMONY_LIGHT -> context.getString(R.string.theme_entry_green_harmony_light)
            THEME_GREEN_HARMONY_DARK -> context.getString(R.string.theme_entry_green_harmony_dark)
            THEME_GOLDEN_DAWN_LIGHT -> context.getString(R.string.theme_entry_golden_dawn_light)
            THEME_DEEP_WATERS_DARK -> context.getString(R.string.theme_entry_deep_waters_dark)

            else -> context.getString(R.string.theme_entry_system)
        }
    }

    fun applyInitialTheme(context: Context) {
        val savedModeValue = getThemeMode(context)
        val nightMode = getNightMode(savedModeValue)
        val themeResId = getThemeResId(savedModeValue)
        Log.d(TAG, "Applying initial theme: savedValue='$savedModeValue', nightMode=$nightMode, themeResId=$themeResId")
        AppCompatDelegate.setDefaultNightMode(nightMode)
        context.setTheme(themeResId)
    }

    // ===========================================
    // ======= Yuxu Taymeri ilə bağlı funksiyalar =======
    // ===========================================
    fun saveSleepTimerMinutes(context: Context, totalMinutes: Int) {
        getPrefs(context).edit().putInt(KEY_SLEEP_TIMER_MINUTES, totalMinutes).apply()
    }

    fun getSleepTimerMinutes(context: Context): Int {
        return getPrefs(context).getInt(KEY_SLEEP_TIMER_MINUTES, 0)
    }

    // ===========================================
    // ====== Oxuma Seçimləri ilə bağlı funksiyalar ======
    // ===========================================
    fun savePlayWithOthers(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_PLAY_WITH_OTHERS, enabled).apply()
    }
    fun getPlayWithOthers(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_PLAY_WITH_OTHERS, true)
    }

    fun saveGaplessPlayback(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_GAPLESS_PLAYBACK, enabled).apply()
    }
    fun getGaplessPlayback(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_GAPLESS_PLAYBACK, false)
    }

    fun saveCrossfadeSeconds(context: Context, seconds: Int) {
        getPrefs(context).edit().putInt(KEY_CROSSFADE_SECONDS, seconds).apply()
    }
    fun getCrossfadeSeconds(context: Context): Int {
        return getPrefs(context).getInt(KEY_CROSSFADE_SECONDS, 0)
    }

    // ==================================================
    // ========== FAVORİTLƏR İLƏ BAĞLI FUNKSİYALAR ==========
    // ==================================================
    fun getFavoriteSongIds(context: Context): Set<String> {
        return getPrefs(context).getStringSet(KEY_FAVORITE_SONG_IDS, emptySet()) ?: emptySet()
    }

    fun addFavoriteSongId(context: Context, songId: String) {
        val favorites = getFavoriteSongIds(context).toMutableSet()
        if (favorites.add(songId)) {
            saveFavoriteSet(context, favorites)
        }
    }

    fun removeFavoriteSongId(context: Context, songId: String) {
        val favorites = getFavoriteSongIds(context).toMutableSet()
        if (favorites.remove(songId)) {
            saveFavoriteSet(context, favorites)
        }
    }

    fun isSongFavorite(context: Context, songId: String): Boolean {
        return getFavoriteSongIds(context).contains(songId)
    }

    fun saveFavoriteSet(context: Context, favoriteIds: Set<String>) {
        Log.d(TAG, "Saving new favorite set. Count: ${favoriteIds.size}")
        getPrefs(context).edit().putStringSet(KEY_FAVORITE_SONG_IDS, favoriteIds).apply()
    }

    // ========================================================
    // === PERSISTENCE ÜÇÜN OXUTMA PARAMETRLƏRİ/VƏZİYYƏTİ ===
    // ========================================================
    fun savePlaybackSpeed(context: Context, speed: Float) {
        getPrefs(context).edit().putFloat(KEY_PLAYBACK_SPEED, speed).apply()
    }
    fun getPlaybackSpeed(context: Context): Float {
        return getPrefs(context).getFloat(KEY_PLAYBACK_SPEED, 1.0f)
    }

    fun saveRepeatMode(context: Context, repeatMode: Int) {
        getPrefs(context).edit().putInt(KEY_REPEAT_MODE, repeatMode).apply()
    }
    fun getRepeatMode(context: Context): Int {
        return getPrefs(context).getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
    }

    fun saveShuffleMode(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SHUFFLE_MODE, enabled).apply()
    }
    fun getShuffleMode(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SHUFFLE_MODE, false)
    }

    fun saveLastTrackMediaId(context: Context, mediaId: String?) {
        putString(context, KEY_LAST_TRACK_MEDIA_ID, mediaId)
    }
    fun getLastTrackMediaId(context: Context): String? {
        return getString(context, KEY_LAST_TRACK_MEDIA_ID)
    }

    fun saveLastTrackPosition(context: Context, positionMs: Long) {
        val posToSave = if (positionMs < 0) 0L else positionMs
        getPrefs(context).edit().putLong(KEY_LAST_TRACK_POSITION, posToSave).apply()
    }
    fun getLastTrackPosition(context: Context): Long {
        return getPrefs(context).getLong(KEY_LAST_TRACK_POSITION, 0L)
    }

    // ========================================================
    // ========== SIRALAMA NÖVÜ (SORT ORDER) ==========
    // ========================================================
    fun saveSortOrderName(context: Context, sortOrderName: String) {
        putString(context, KEY_SORT_ORDER_NAME, sortOrderName)
    }
    fun getSortOrderName(context: Context): String {
        val defaultSortName = SortOrder.BY_A_TO_Z.name
        return getString(context, KEY_SORT_ORDER_NAME, defaultSortName) ?: defaultSortName
    }

    // ========================================================
    // ======== OXUTMA NÖVBƏSİ (PLAY QUEUE) =========
    // ========================================================
    fun saveLastQueueMediaIds(context: Context, mediaIds: List<String>?) {
        val idsString = mediaIds?.takeIf { it.isNotEmpty() }?.joinToString(QUEUE_ID_DELIMITER)
        putString(context, KEY_LAST_QUEUE_MEDIA_IDS, idsString)
    }
    fun getLastQueueMediaIds(context: Context): List<String> {
        val idsString = getString(context, KEY_LAST_QUEUE_MEDIA_IDS)
        return if (idsString.isNullOrBlank()) {
            emptyList()
        } else {
            idsString.split(QUEUE_ID_DELIMITER).filter { it.isNotBlank() }
        }
    }

    fun saveLastQueueIndex(context: Context, index: Int) {
        getPrefs(context).edit().putInt(KEY_LAST_QUEUE_INDEX, index.coerceAtLeast(0)).apply()
    }
    fun getLastQueueIndex(context: Context): Int {
        return getPrefs(context).getInt(KEY_LAST_QUEUE_INDEX, 0)
    }

    // ========================================================
    // ========== VİDJET MƏLUMATLARI ==========
    // ========================================================
    fun saveWidgetTrackTitle(context: Context, title: String?) {
        putString(context, KEY_WIDGET_TRACK_TITLE, title)
    }
    fun getWidgetTrackTitle(context: Context): String? {
        return getString(context, KEY_WIDGET_TRACK_TITLE)
    }

    fun saveWidgetArtistName(context: Context, artist: String?) {
        putString(context, KEY_WIDGET_ARTIST_NAME, artist)
    }
    fun getWidgetArtistName(context: Context): String? {
        return getString(context, KEY_WIDGET_ARTIST_NAME)
    }

    fun saveWidgetAlbumArtUri(context: Context, uriString: String?) {
        putString(context, KEY_WIDGET_ALBUM_ART_URI, uriString)
    }
    fun getWidgetAlbumArtUri(context: Context): String? {
        return getString(context, KEY_WIDGET_ALBUM_ART_URI)
    }

    fun saveWidgetIsPlaying(context: Context, isPlaying: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_WIDGET_IS_PLAYING, isPlaying).apply()
    }
    fun getWidgetIsPlaying(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_WIDGET_IS_PLAYING, false)
    }

    fun saveCurrentWidgetTrackInfo(context: Context, mediaItem: MediaItem?, isPlaying: Boolean) {
        val editor = getPrefs(context).edit()
        editor.putString(KEY_WIDGET_TRACK_TITLE, mediaItem?.mediaMetadata?.title?.toString())
        editor.putString(KEY_WIDGET_ARTIST_NAME, mediaItem?.mediaMetadata?.artist?.toString())
        editor.putString(KEY_WIDGET_ALBUM_ART_URI, mediaItem?.mediaMetadata?.artworkUri?.toString())
        editor.putBoolean(KEY_WIDGET_IS_PLAYING, isPlaying)
        editor.apply()
    }

    // ========================================================
    // ========== DİL SEÇİMİ ==========
    // ========================================================
    fun saveSelectedLanguage(context: Context, languageCode: String) {
        val editor = getPrefs(context).edit()
        if (languageCode == "system") {
            editor.remove(KEY_SELECTED_LANGUAGE)
        } else {
            editor.putString(KEY_SELECTED_LANGUAGE, languageCode)
        }
        editor.apply()
    }

    fun getSelectedLanguage(context: Context): String? {
        return getString(context, KEY_SELECTED_LANGUAGE)
    }

    fun updateAppLocale(context: Context): Context {
        val selectedLanguage = getSelectedLanguage(context)
        val localeToSet: Locale = if (selectedLanguage != null && selectedLanguage != "system") {
            Locale(selectedLanguage)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.resources.configuration.locales.get(0) ?: Locale.getDefault()
            } else {
                @Suppress("DEPRECATION")
                context.resources.configuration.locale ?: Locale.getDefault()
            }
        }
        Locale.setDefault(localeToSet)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(localeToSet)
        return context.createConfigurationContext(configuration)
    }

    // =================================================================
    // === İSTİFADƏÇİNİN ƏLAVƏ ETDİYİ ARXA FONLAR ÜÇÜN YENİ METODLAR ===
    // =================================================================
    fun saveUserAddedBackgroundPaths(context: Context, paths: Set<String>) {
        Log.d(TAG, "Saving user added background paths. Count: ${paths.size}")
        getPrefs(context).edit().putStringSet(KEY_USER_ADDED_BACKGROUND_PATHS, paths).apply()
    }

    fun getUserAddedBackgroundPaths(context: Context): MutableSet<String> {
        val paths = getPrefs(context).getStringSet(KEY_USER_ADDED_BACKGROUND_PATHS, emptySet()) ?: emptySet()
        Log.d(TAG, "Getting user added background paths. Count: ${paths.size}")
        return paths.toMutableSet()
    }

    fun addUserBackgroundPath(context: Context, path: String) {
        val currentPaths = getUserAddedBackgroundPaths(context)
        if (currentPaths.add(path)) {
            saveUserAddedBackgroundPaths(context, currentPaths)
            Log.d(TAG, "Added new user background path: $path")
        } else {
            Log.d(TAG, "User background path already exists: $path")
        }
    }

    fun removeUserBackgroundPath(context: Context, path: String) {
        val currentPaths = getUserAddedBackgroundPaths(context)
        if (currentPaths.remove(path)) {
            saveUserAddedBackgroundPaths(context, currentPaths)
            Log.d(TAG, "Removed user background path: $path")
        } else {
            Log.d(TAG, "User background path not found to remove: $path")
        }
    }
    // =================================================================

} // PrefsHelper obyektinin sonu