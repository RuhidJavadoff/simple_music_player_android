// com/ruhidjavadoff/sadmusiqialar/data/Music.kt
package com.ruhidjavadoff.sadmusiqialar.data

import android.net.Uri
import android.os.Parcelable // Parcelable importu
import kotlinx.parcelize.Parcelize // Parcelize importu

@Parcelize
data class Music(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val path: String,
    val contentUri: Uri,    // Mahnının öz fayl URI-si (qalsın)
    val albumArtUri: Uri?   // <-- ŞƏKİL ÜÇÜN ƏSAS BUNU İSTİFADƏ EDƏCƏYİK
): Parcelable