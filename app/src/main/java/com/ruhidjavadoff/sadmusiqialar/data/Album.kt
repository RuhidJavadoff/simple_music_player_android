package com.ruhidjavadoff.sadmusiqialar.data

import android.net.Uri

/**
 * Bir albom haqqında məlumatları saxlayan data class.
 */
data class Album(
    val id: Long,               // Albomun MediaStore-dakı unikal ID-si
    val title: String,          // Albomun adı
    val artistName: String,     // Albomun (və ya əsas ifaçısının) adı
    val artUri: Uri?,           // Albom üzlüyünün URI-si (əgər varsa)
    val numberOfSongs: Int     // Albomdakı mahnı sayı
)