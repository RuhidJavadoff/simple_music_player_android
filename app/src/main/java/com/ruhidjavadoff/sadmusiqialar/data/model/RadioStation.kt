package com.ruhidjavadoff.sadmusiqialar.data.model // Və ya uyğun paket adı

data class RadioStation(
    val id: String, // Stansiyanın unikal ID-si
    val name: String, // Stansiyanın adı
    val broadcaster: String?, // Yayımçı və ya mənbə (məsələn, "Archive.org")
    val streamUrl: String, // Səs axınının URL-i
    val artworkUrl: String?, // Stansiya şəklinin URL-i (əgər varsa)
    val genre: String? = null, // Janr (istəyə bağlı)
    val country: String? = null // Ölkə (istəyə bağlı)
    // Lazım olan digər məlumatları əlavə edə bilərsiniz
)
