package com.ruhidjavadoff.sadmusiqialar.ui.model // Yaxud sizin uyğun paketiniz

import androidx.annotation.DrawableRes

data class LanguageOption(
    val code: String, // Məsələn, "az", "en", "system" (sistem dili üçün xüsusi kod)
    val displayName: String, // Məsələn, "Azərbaycan dili", "English"
    @DrawableRes val flagResId: Int? = null, // Bayraq üçün drawable ID-si (opsional)
    var isSelected: Boolean = false
)
