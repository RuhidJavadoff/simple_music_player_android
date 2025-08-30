// File: com/ruhidjavadoff/sadmusiqialar/ui/model/RadioStation.kt
package com.ruhidjavadoff.sadmusiqialar.ui.model

data class RadioStation( // com.ruhidjavadoff.sadmusiqialar.ui.model.RadioStation
    val id: String,
    val name: String,
    val streamUrl: String,
    val broadcaster: String? = null,
    val thumbnailUrl: String? = null)


