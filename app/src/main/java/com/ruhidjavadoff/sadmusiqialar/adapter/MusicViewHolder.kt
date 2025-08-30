package com.ruhidjavadoff.sadmusiqialar.adapter // Və ya sizin ViewHolder-ın yerləşdiyi paket

import android.view.View
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.airbnb.lottie.LottieAnimationView
import com.ruhidjavadoff.sadmusiqialar.R // R sinfini import etməyi unutmayın

// RecyclerView-dəki hər bir elementin görünüşlərini (views) saxlayır
class MusicViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

    val albumArt: ImageView = itemView.findViewById(R.id.imageViewAlbumArt)
    val trackTitle: TextView = itemView.findViewById(R.id.textViewMusicTitle)
    val artistName: TextView = itemView.findViewById(R.id.textViewMusicArtist)
    val moreOptions: ImageButton = itemView.findViewById(R.id.btn_more_options)
    val songSelectCheckBox: CheckBox = itemView.findViewById(R.id.checkbox_select_song)
    val lottiePlayingIndicator: LottieAnimationView = itemView.findViewById(R.id.lottie_playing_indicator)
}
