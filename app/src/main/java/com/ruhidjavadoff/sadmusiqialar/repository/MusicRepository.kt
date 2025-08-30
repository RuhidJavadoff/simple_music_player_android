package com.ruhidjavadoff.sadmusiqialar.repository

import android.app.RecoverableSecurityException // YENİ import
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender // YENİ import
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.ruhidjavadoff.sadmusiqialar.data.Album
import com.ruhidjavadoff.sadmusiqialar.data.Music // Music data sinifinizdə contentUri və path olmalıdır
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Silmə əməliyyatının nəticəsini saxlamaq üçün data class
// Bu, sinifdən kənarda və ya başqa bir faylda da təyin oluna bilər
data class DeletionResult(
    val wasDeletedImmediately: Boolean,
    val recoveryPendingIntent: IntentSender? = null,
    val errorMessage: String? = null,
    val songTitle: String // Hansı mahnının silinməyə çalışıldığını bilmək üçün
)

// Musiqi və albom məlumatlarını almaq üçün məsuliyyət daşıyan sinif
class MusicRepository(private val context: Context) {

    private val TAG = "MusicRepository"
    private val MIN_DURATION_MS = 60000L // 60 saniyə

    suspend fun getMusicList(): List<Music> = withContext(Dispatchers.IO) {
        Log.d(TAG, "Repository: Musiqi axtarışı başladı (minimum müddət: ${MIN_DURATION_MS}ms)...")
        val tempList = mutableListOf<Music>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.ALBUM_ID
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )
            cursor?.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val pathColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val albumIdColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

                while (it.moveToNext()) {
                    val id = it.getLong(idColumn)
                    val title = it.getString(titleColumn) ?: "Unknown Title"
                    val artist = it.getString(artistColumn) ?: "Unknown Artist"
                    val album = it.getString(albumColumn) ?: "Unknown Album"
                    val duration = it.getLong(durationColumn)
                    val path = it.getString(pathColumn) ?: ""
                    val currentAlbumId = it.getLong(albumIdColumn)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                    )
                    val albumArtUri: Uri? = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        currentAlbumId
                    )

                    // Əmin olun ki, Music data sinifiniz bu parametrləri gözləyir
                    val music = Music(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = duration,
                        path = path,
                        contentUri = contentUri,
                        albumArtUri = albumArtUri
                    )
                    tempList.add(music)
                }
                Log.d(TAG, "Repository: ${tempList.size} musiqi faylı tapıldı.")
            } ?: run {
                Log.e(TAG, "Repository: Musiqi query null cursor qaytardı.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Repository: Musiqi fayllarını oxuyarkən xəta baş verdi", e)
            return@withContext emptyList<Music>()
        }
        return@withContext tempList
    }

    suspend fun getAlbumList(): List<Album> = withContext(Dispatchers.IO) {
        Log.d(TAG, "Repository: Albom axtarışı başladı...")
        val albumList = mutableListOf<Album>()
        val projection = arrayOf(
            MediaStore.Audio.Albums._ID,
            MediaStore.Audio.Albums.ALBUM,
            MediaStore.Audio.Albums.ARTIST,
            MediaStore.Audio.Albums.NUMBER_OF_SONGS
        )
        val selection: String? = null
        val selectionArgs: Array<String>? = null
        val sortOrder = "${MediaStore.Audio.Albums.ALBUM} ASC"
        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, projection, selection, selectionArgs, sortOrder
            )
            cursor?.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Albums._ID)
                val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Albums.ALBUM)
                val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Albums.ARTIST)
                val songCountColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Albums.NUMBER_OF_SONGS)
                while (it.moveToNext()) {
                    val albumIdValue = it.getLong(idColumn)
                    val title = it.getString(titleColumn) ?: "Unknown Album"
                    val artist = it.getString(artistColumn) ?: "Unknown Artist"
                    val songCount = it.getInt(songCountColumn)
                    val artUri: Uri? = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"), albumIdValue
                    )
                    val album = Album(albumIdValue, title, artist, artUri, songCount)
                    albumList.add(album)
                }
                Log.d(TAG, "Repository: ${albumList.size} albom tapıldı.")
            } ?: run { Log.e(TAG, "Repository: Albom query null cursor qaytardı.") }
        } catch (e: Exception) { Log.e(TAG, "Repository: Albomları oxuyarkən xəta baş verdi", e); return@withContext emptyList<Album>() }
        return@withContext albumList
    }

    suspend fun getSongsForAlbum(albumId: Long): List<Music> = withContext(Dispatchers.IO) {
        Log.d(TAG, "Repository: '$albumId' ID-li albom üçün mahnı axtarışı başladı...")
        val songList = mutableListOf<Music>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.ALBUM_ID
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ? AND ${MediaStore.Audio.Media.ALBUM_ID} = ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString(), albumId.toString())
        val sortOrder = "${MediaStore.Audio.Media.TRACK} ASC, ${MediaStore.Audio.Media.TITLE} ASC"
        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, selectionArgs, sortOrder
            )
            cursor?.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumNameColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val pathColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val currentAlbumIdColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                while (it.moveToNext()) {
                    val id = it.getLong(idColumn)
                    val title = it.getString(titleColumn) ?: "Unknown Title"
                    val artist = it.getString(artistColumn) ?: "Unknown Artist"
                    val albumName = it.getString(albumNameColumn) ?: "Unknown Album"
                    val duration = it.getLong(durationColumn)
                    val path = it.getString(pathColumn) ?: ""
                    val actualAlbumId = it.getLong(currentAlbumIdColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val albumArtUri: Uri? = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), actualAlbumId)
                    val music = Music(id, title, artist, albumName, duration, path, contentUri, albumArtUri)
                    songList.add(music)
                }
                Log.d(TAG, "Repository: '$albumId' ID-li albom üçün ${songList.size} mahnı tapıldı.")
            } ?: run { Log.e(TAG, "Repository: '$albumId' ID-li albom üçün mahnı query null cursor qaytardı.") }
        } catch (e: Exception) { Log.e(TAG, "Repository: '$albumId' ID-li albom üçün mahnıları oxuyarkən xəta baş verdi", e); return@withContext emptyList<Music>() }
        return@withContext songList
    }

    suspend fun getAlbumById(albumIdToFind: Long): Album? = withContext(Dispatchers.IO) {
        Log.d(TAG, "Repository: '$albumIdToFind' ID-li albom axtarılır...")
        var album: Album? = null
        val projection = arrayOf(
            MediaStore.Audio.Albums._ID, MediaStore.Audio.Albums.ALBUM,
            MediaStore.Audio.Albums.ARTIST, MediaStore.Audio.Albums.NUMBER_OF_SONGS
        )
        val selection = "${MediaStore.Audio.Albums._ID} = ?"
        val selectionArgs = arrayOf(albumIdToFind.toString())
        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, projection, selection, selectionArgs, null
            )
            cursor?.use {
                if (it.moveToFirst()) {
                    val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Albums._ID))
                    val title = it.getString(it.getColumnIndexOrThrow(MediaStore.Audio.Albums.ALBUM)) ?: "Unknown Album"
                    val artist = it.getString(it.getColumnIndexOrThrow(MediaStore.Audio.Albums.ARTIST)) ?: "Unknown Artist"
                    val songCount = it.getInt(it.getColumnIndexOrThrow(MediaStore.Audio.Albums.NUMBER_OF_SONGS))
                    val artUri: Uri? = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), id)
                    album = Album(id, title, artist, artUri, songCount)
                    Log.d(TAG, "Repository: '$albumIdToFind' ID-li albom tapıldı: $title")
                } else { Log.w(TAG, "Repository: '$albumIdToFind' ID-li albom tapılmadı.") }
            } ?: run { Log.e(TAG, "Repository: '$albumIdToFind' ID-li albom üçün query null cursor qaytardı.") }
        } catch (e: Exception) { Log.e(TAG, "Repository: '$albumIdToFind' ID-li albomu oxuyarkən xəta baş verdi", e) }
        return@withContext album
    }

    // --- DÜZƏLDİLMİŞ: Mahnını Silmək Üçün Funksiya ---
    suspend fun deleteSong(song: Music): DeletionResult = withContext(Dispatchers.IO) {
        Log.i(TAG, "Silinməyə cəhd edilir: '${song.title}' (ID: ${song.id}, Path: ${song.path}, URI: ${song.contentUri})")

        // Android 10 (API 29) və daha yuxarı versiyalar üçün
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) { // Daha doğrusu API 30 (Android 11) createDeleteRequest üçün
            try {
                // MediaStore-dan silmə tələbi yarat (istifadəçidən təsdiq istəyəcək)
                val urisToDelete = listOf(song.contentUri)
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, urisToDelete)
                Log.i(TAG, "API ${Build.VERSION.SDK_INT}: MediaStore.createDeleteRequest yaradıldı.")
                // Bu PendingIntent Fragment tərəfindən ActivityResultLauncher ilə başladılmalıdır.
                return@withContext DeletionResult(
                    wasDeletedImmediately = false, // Təsdiq gözlənilir
                    recoveryPendingIntent = pendingIntent.intentSender,
                    songTitle = song.title
                )
            } catch (e: SecurityException) {
                // Bu xəta createDeleteRequest-in özü üçün baş verərsə (az ehtimallıdır)
                Log.e(TAG, "API ${Build.VERSION.SDK_INT}: createDeleteRequest zamanı SecurityException: ${song.title}", e)
                return@withContext DeletionResult(false, errorMessage = "SecurityException: ${e.message}", songTitle = song.title)
            } catch (e: Exception) {
                Log.e(TAG, "API ${Build.VERSION.SDK_INT}: createDeleteRequest zamanı ümumi xəta: ${song.title}", e)
                return@withContext DeletionResult(false, errorMessage = "Exception: ${e.message}", songTitle = song.title)
            }
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) { // API 29 (Android 10) üçün xüsusi hal
            try {
                // API 29-da RecoverableSecurityException tutmağa çalışırıq
                context.contentResolver.delete(song.contentUri, null, null)
                Log.i(TAG, "API 29: MediaStore-dan '${song.title}' qeydi uğurla silindi (ehtimal ki, fayl da silindi).")
                return@withContext DeletionResult(wasDeletedImmediately = true, songTitle = song.title)
            } catch (e: SecurityException) {
                if (e is RecoverableSecurityException) {
                    Log.i(TAG, "API 29: RecoverableSecurityException tutuldu. IntentSender göndərilir.")
                    return@withContext DeletionResult(false, recoveryPendingIntent = e.userAction.actionIntent.intentSender, songTitle = song.title)
                } else {
                    Log.e(TAG, "API 29: MediaStore-dan silərkən qeyri-recoverable SecurityException: ${song.title}", e)
                    return@withContext DeletionResult(false, errorMessage = "SecurityException: ${e.message}", songTitle = song.title)
                }
            } catch (e: Exception) {
                Log.e(TAG, "API 29: MediaStore-dan silərkən ümumi xəta: ${song.title}", e)
                return@withContext DeletionResult(false, errorMessage = "Exception: ${e.message}", songTitle = song.title)
            }
        }
        else { // Android 10-dan (API 29) əvvəlki versiyalar üçün
            var fileDeleted = false
            var mediaStoreEntryDeleted = false
            // 1. Faylı fiziki olaraq silməyə cəhd et
            try {
                if (song.path.isNotEmpty()) {
                    val file = File(song.path)
                    if (file.exists()) {
                        if (file.delete()) {
                            fileDeleted = true
                            Log.i(TAG, "Fayl uğurla silindi (API < 29): ${song.path}")
                        } else {
                            Log.w(TAG, "Faylı silmək mümkün olmadı (API < 29): ${song.path}")
                        }
                    } else {
                        Log.w(TAG, "Silinəcək fayl tapılmadı (API < 29): ${song.path}")
                        fileDeleted = true // Fayl yoxdursa, bu addımı uğurlu say
                    }
                } else {
                    Log.w(TAG, "Mahnı üçün fayl yolu boşdur (API < 29).")
                    fileDeleted = true
                }
            } catch (e: Exception) {
                Log.e(TAG, "Faylı silərkən xəta (API < 29): ${song.path}", e)
            }

            // 2. MediaStore-dan mahnının qeydini sil
            try {
                val selection = "${MediaStore.Audio.Media._ID} = ?"
                val selectionArgs = arrayOf(song.id.toString())
                val deletedRows = context.contentResolver.delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, selection, selectionArgs)
                if (deletedRows > 0) {
                    mediaStoreEntryDeleted = true
                    Log.i(TAG, "MediaStore-dan '${song.title}' qeydi uğurla silindi (API < 29).")
                } else {
                    Log.w(TAG, "MediaStore-dan '${song.title}' qeydi silinmədi (API < 29).")
                }
            } catch (e: Exception) {
                Log.e(TAG, "MediaStore-dan '${song.title}' qeydini silərkən xəta (API < 29)", e)
            }
            val overallSuccess = fileDeleted && mediaStoreEntryDeleted
            return@withContext DeletionResult(
                wasDeletedImmediately = overallSuccess,
                errorMessage = if (!overallSuccess) "Silmə əməliyyatı uğursuz oldu (API < 29)" else null,
                songTitle = song.title
            )
        }
    }
    // --- Mahnını Silmək Üçün Funksiya BİTDİ ---
}
