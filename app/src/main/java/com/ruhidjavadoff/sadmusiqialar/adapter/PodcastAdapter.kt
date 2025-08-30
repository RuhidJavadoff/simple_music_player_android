package com.ruhidjavadoff.sadmusiqialar.adapter // Paket adınızı yoxlayın

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils // Animasiya üçün import
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.model.AudioResult // Sizin AudioResult modeliniz
import com.ruhidjavadoff.sadmusiqialar.databinding.ItemPodcastBinding // Sizin item_podcast.xml üçün ViewBinding

class PodcastAdapter(private val onItemClicked: (AudioResult) -> Unit) :
    ListAdapter<AudioResult, PodcastAdapter.PodcastViewHolder>(PodcastDiffCallback()) {

    // YENİ: Hazırda ifa olunan podkastın ID-si və ifa vəziyyətini saxlamaq üçün
    private var currentPlayingAudioId: String? = null
    private var isAudioPlaying: Boolean = false

    // YENİ: Fragment-dən bu məlumatları adapterə ötürmək üçün metod
    fun updatePlaybackState(audioId: String?, isPlaying: Boolean) {
        val oldPlayingId = currentPlayingAudioId
        val oldIsPlaying = isAudioPlaying

        currentPlayingAudioId = audioId
        isAudioPlaying = isPlaying

        // Əvvəl ifa olunan elementin görünüşünü yenilə (əgər dəyişibsə)
        if (oldPlayingId != null && (oldPlayingId != currentPlayingAudioId || oldIsPlaying != isAudioPlaying)) {
            currentList.indexOfFirst { it.id == oldPlayingId }.takeIf { it != -1 }?.let {
                notifyItemChanged(it)
            }
        }
        // Yeni ifa olunan elementin görünüşünü yenilə (əgər dəyişibsə)
        if (currentPlayingAudioId != null && (currentPlayingAudioId != oldPlayingId || isAudioPlaying != oldIsPlaying)) {
            currentList.indexOfFirst { it.id == currentPlayingAudioId }.takeIf { it != -1 }?.let {
                notifyItemChanged(it)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PodcastViewHolder {
        val binding =
            ItemPodcastBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PodcastViewHolder(binding) // onItemClicked artıq init blokunda idarə olunur
    }

    override fun onBindViewHolder(holder: PodcastViewHolder, position: Int) {
        val podcast = getItem(position)
        // ViewHolder-a adapterdəki cari ifa vəziyyətini ötürürük
        holder.bind(podcast, podcast.id == currentPlayingAudioId && isAudioPlaying)
    }

    inner class PodcastViewHolder(private val binding: ItemPodcastBinding) :
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onItemClicked(getItem(position))
                }
            }
        }

        // bind metoduna indi bu elementin ifa olunub-olunmadığını bildirən bir boolean parametr əlavə edirik
        fun bind(podcast: AudioResult, isThisAudioPlaying: Boolean) {
            binding.textViewPodcastTitle.text = podcast.title ?: itemView.context.getString(R.string.unknown_title) // String resursu istifadə edin
            binding.textViewPodcastCreator.text = podcast.creator ?: itemView.context.getString(R.string.unknown_artist) // String resursu istifadə edin

            val licenseText = if (podcast.license != null && podcast.licenseVersion != null) {
                "${podcast.license.uppercase()} ${podcast.licenseVersion}"
            } else if (podcast.license != null) {
                podcast.license.uppercase()
            } else {
                null
            }

            if (licenseText != null) {
                binding.textViewPodcastLicense.text = licenseText
                binding.textViewPodcastLicense.visibility = View.VISIBLE
            } else {
                binding.textViewPodcastLicense.visibility = View.GONE
            }

            binding.imageViewPodcastThumbnail.load(podcast.thumbnailUrl) {
                placeholder(R.drawable.ic_podcast_placeholder) // Sizin placeholder ikonunuz
                error(R.drawable.ic_broken_image_placeholder) // Sizin xəta ikonunuz
                crossfade(true)
            }

            // YANIB-SÖNƏN İNDİKATORUN İDARƏ EDİLMƏSİ
            // item_podcast.xml-də imageViewPodcastPlayingIndicator ID-li ImageView olmalıdır
            // və onun android:src="@drawable/ic_podcastplay" olmalıdır.
            if (isThisAudioPlaying) {
                binding.imageViewPodcastPlayingIndicator.visibility = View.VISIBLE
                val blinkAnimation = AnimationUtils.loadAnimation(binding.root.context, R.anim.blinking_effect)
                binding.imageViewPodcastPlayingIndicator.startAnimation(blinkAnimation)
            } else {
                binding.imageViewPodcastPlayingIndicator.visibility = View.GONE
                binding.imageViewPodcastPlayingIndicator.clearAnimation() // Animasiyanı dayandır
            }
        }
    }
}

class PodcastDiffCallback : DiffUtil.ItemCallback<AudioResult>() {
    override fun areItemsTheSame(oldItem: AudioResult, newItem: AudioResult): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: AudioResult, newItem: AudioResult): Boolean {
        return oldItem == newItem
    }
}
