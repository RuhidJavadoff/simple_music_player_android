// File: com/ruhidjavadoff/sadmusiqialar/adapter/RadioAdapter.kt
package com.ruhidjavadoff.sadmusiqialar.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils // Animasiya üçün import
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.ItemRadioStationBinding
import com.ruhidjavadoff.sadmusiqialar.ui.model.RadioStation as UiRadioStation

class RadioAdapter(
    private val onItemClicked: (UiRadioStation) -> Unit,
    private val onPlayButtonClicked: (UiRadioStation) -> Unit
) : ListAdapter<UiRadioStation, RadioAdapter.RadioViewHolder>(RadioDiffCallback()) {

    // YENİ: Hazırda ifa olunan stansiyanın ID-si və ifa vəziyyətini saxlamaq üçün
    private var currentPlayingStationId: String? = null
    private var isCurrentlyPlaying: Boolean = false

    // YENİ: Fragment-dən bu məlumatları adapterə ötürmək üçün metod
    fun updatePlaybackState(playingStationId: String?, isPlaying: Boolean) {
        val oldPlayingId = currentPlayingStationId
        val oldIsPlaying = isCurrentlyPlaying

        val newPlayingId = playingStationId
        val newIsPlaying = isPlaying

        currentPlayingStationId = newPlayingId
        isCurrentlyPlaying = newIsPlaying

        // Əvvəl ifa olunan elementin görünüşünü yenilə (əgər dəyişibsə)
        if (oldPlayingId != null && (oldPlayingId != newPlayingId || oldIsPlaying != newIsPlaying)) {
            currentList.indexOfFirst { it.id == oldPlayingId }.takeIf { it != -1 }?.let {
                notifyItemChanged(it)
            }
        }
        // Yeni ifa olunan elementin görünüşünü yenilə (əgər dəyişibsə)
        if (newPlayingId != null && (newPlayingId != oldPlayingId || newIsPlaying != oldIsPlaying)) {
            currentList.indexOfFirst { it.id == newPlayingId }.takeIf { it != -1 }?.let {
                notifyItemChanged(it)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RadioViewHolder {
        val binding = ItemRadioStationBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        // ViewHolder-a indi currentPlayingStationId və isCurrentlyPlaying ötürülmür,
        // çünki onlar adapterin property-ləridir və bind metodunda birbaşa istifadə ediləcək.
        return RadioViewHolder(binding, onItemClicked, onPlayButtonClicked)
    }

    override fun onBindViewHolder(holder: RadioViewHolder, position: Int) {
        val radioStation = getItem(position)
        // ViewHolder-a adapterdəki cari ifa vəziyyətini ötürürük
        holder.bind(radioStation, radioStation.id == currentPlayingStationId && isCurrentlyPlaying)
    }

    class RadioViewHolder(
        private val binding: ItemRadioStationBinding,
        private val onItemClicked: (UiRadioStation) -> Unit,
        private val onPlayButtonClicked: (UiRadioStation) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        // bind metoduna indi bu elementin ifa olunub-olunmadığını bildirən bir boolean parametr əlavə edirik
        fun bind(station: UiRadioStation, isThisStationPlaying: Boolean) {
            binding.textViewRadioStationName.text = station.name

            if (!station.thumbnailUrl.isNullOrEmpty()) {
                binding.imageViewRadioItemArt.load(station.thumbnailUrl) {
                    placeholder(R.drawable.radiobackground)
                    error(R.drawable.radiobackground)
                    crossfade(true)
                }
            } else {
                binding.imageViewRadioItemArt.setImageResource(R.drawable.radiobackground)
            }

            if (station.broadcaster != null) {
                binding.textViewRadioStationBroadcaster.text = station.broadcaster
                binding.textViewRadioStationBroadcaster.visibility = View.VISIBLE
            } else {
                binding.textViewRadioStationBroadcaster.visibility = View.GONE
            }

            binding.root.setOnClickListener {
                onItemClicked(station)
            }

            binding.imageButtonPlayRadioItem.setOnClickListener {
                onPlayButtonClicked(station)
            }

            // YANIB-SÖNƏN İNDİKATORUN İDARƏ EDİLMƏSİ
            if (isThisStationPlaying) {
                binding.imageViewPlayingIndicator.visibility = View.VISIBLE
                val blinkAnimation = AnimationUtils.loadAnimation(binding.root.context, R.anim.blinking_effect)
                binding.imageViewPlayingIndicator.startAnimation(blinkAnimation)
            } else {
                binding.imageViewPlayingIndicator.visibility = View.GONE
                binding.imageViewPlayingIndicator.clearAnimation() // Animasiyanı dayandır
            }
        }
    }

    class RadioDiffCallback : DiffUtil.ItemCallback<UiRadioStation>() {
        override fun areItemsTheSame(oldItem: UiRadioStation, newItem: UiRadioStation): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: UiRadioStation, newItem: UiRadioStation): Boolean {
            return oldItem == newItem
        }
    }
}