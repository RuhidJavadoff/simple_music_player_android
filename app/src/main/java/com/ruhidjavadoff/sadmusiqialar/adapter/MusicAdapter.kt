package com.ruhidjavadoff.sadmusiqialar.adapter

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.ColorFilter // ColorFilter üçün import
import android.graphics.PorterDuff // SimpleColorFilter üçün lazım ola bilər
import android.graphics.PorterDuffColorFilter // SimpleColorFilter üçün lazım ola bilər
import android.util.Log
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieProperty // YENİ IMPORT
import com.airbnb.lottie.SimpleColorFilter // YENİ IMPORT
import com.airbnb.lottie.model.KeyPath // YENİ IMPORT
import com.airbnb.lottie.value.LottieValueCallback // YENİ IMPORT
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper

// MusicViewHolder sinfiniz (əvvəlki kimi)

class MusicAdapter(
    internal var musicList: List<Music>,
    private val onItemClick: (Music) -> Unit,
    private val onMoreOptionsClick: (Music, View) -> Unit,
    private val onEnterSelectionMode: () -> Unit,
    private val onExitSelectionMode: () -> Unit,
    private val onSelectionCountChanged: (count: Int) -> Unit
) : RecyclerView.Adapter<MusicViewHolder>() {

    private val TAG = "MusicAdapterLogs"
    var isSelectionModeEnabled: Boolean = false
    val selectedItems = mutableSetOf<Long>()
    private var currentPlayingSongIdInternal: Long? = null
    private var isSongCurrentlyPlayingState: Boolean = false
    private var playingCardBackgroundColor: Int? = null
    private var selectionCardBackgroundColor: Int? = null
    private var defaultTitleColor: Int? = null
    private var playingTitleColor: Int? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MusicViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.list_item_music, parent, false)
        return MusicViewHolder(view)
    }

    override fun onBindViewHolder(holder: MusicViewHolder, position: Int) {
        val currentMusic = musicList.getOrNull(position) ?: return
        val context = holder.itemView.context

        val showAlbumArt = PrefsHelper.getShowAlbumArtInList(context)
        val isSelected = selectedItems.contains(currentMusic.id)
        val isThisSongCurrentlyPlaying = currentMusic.id == currentPlayingSongIdInternal && isSongCurrentlyPlayingState

        val titleTextView = holder.trackTitle
        val artistNameTextView = holder.artistName
        val albumArtImageView = holder.albumArt
        val checkBox = holder.songSelectCheckBox
        val moreOptionsButton = holder.moreOptions
        val lottieIndicator = holder.lottiePlayingIndicator
        val cardView = holder.itemView as? MaterialCardView

        val titleParams = titleTextView.layoutParams as ConstraintLayout.LayoutParams

        lottieIndicator.visibility = View.GONE
        lottieIndicator.cancelAnimation()

        // Tema rəngini alaq (məsələn, colorPrimary)
        val themeAccentColor = getThemeColor(context, com.google.android.material.R.attr.colorPrimary)

        if (showAlbumArt) {
            albumArtImageView.visibility = View.VISIBLE
            Glide.with(context)
                .load(currentMusic.albumArtUri ?: currentMusic.contentUri)
                .placeholder(R.drawable.ic_albom)
                .error(R.drawable.ic_albom)
                .fallback(R.drawable.ic_albom)
                .centerCrop()
                .into(albumArtImageView)

            if (isThisSongCurrentlyPlaying) {
                lottieIndicator.visibility = View.VISIBLE
                lottieIndicator.playAnimation()
                // Lottie animasiyasına rəng filtri tətbiq et
                val colorFilter = SimpleColorFilter(themeAccentColor)
                lottieIndicator.addValueCallback(
                    KeyPath("**"), // Bütün elementlərə təsir etsin (tint effekti)
                    LottieProperty.COLOR_FILTER,
                    LottieValueCallback<ColorFilter>(colorFilter)
                )
            } else {
                // Əgər animasiya dayandırılırsa, rəng filtrini də təmizləmək yaxşı olar
                // (əgər eyni LottieAnimationView fərqli kontekstlərdə istifadə olunursa)
                // lottieIndicator.clearValueCallbacks() // və ya spesifik callback-i silmək
            }
            titleParams.startToEnd = albumArtImageView.id
            titleParams.startToStart = ConstraintLayout.LayoutParams.UNSET
            titleParams.marginStart = context.resources.getDimensionPixelSize(R.dimen.title_margin_from_art)
        } else { // Albom şəkli gizlidir
            albumArtImageView.visibility = View.GONE

            if (isThisSongCurrentlyPlaying) {
                lottieIndicator.visibility = View.VISIBLE
                lottieIndicator.playAnimation()
                // Lottie animasiyasına rəng filtri tətbiq et
                val colorFilter = SimpleColorFilter(themeAccentColor)
                lottieIndicator.addValueCallback(
                    KeyPath("**"),
                    LottieProperty.COLOR_FILTER,
                    LottieValueCallback<ColorFilter>(colorFilter)
                )
                titleParams.startToEnd = lottieIndicator.id
                titleParams.startToStart = ConstraintLayout.LayoutParams.UNSET
                titleParams.marginStart = context.resources.getDimensionPixelSize(R.dimen.title_margin_from_art)
            } else {
                if (isSelectionModeEnabled) {
                    titleParams.startToEnd = checkBox.id
                    titleParams.startToStart = ConstraintLayout.LayoutParams.UNSET
                    titleParams.marginStart = context.resources.getDimensionPixelSize(R.dimen.title_margin_from_checkbox_when_art_gone)
                } else {
                    titleParams.startToStart = ConstraintLayout.LayoutParams.PARENT_ID
                    titleParams.startToEnd = ConstraintLayout.LayoutParams.UNSET
                    titleParams.marginStart = context.resources.getDimensionPixelSize(R.dimen.title_margin_from_parent_start_edge_when_art_and_checkbox_gone)
                }
            }
        }
        titleTextView.layoutParams = titleParams

        titleTextView.text = currentMusic.title
        artistNameTextView.text = currentMusic.artist
        titleTextView.isSelected = true

        if (isSelectionModeEnabled) {
            checkBox.visibility = View.VISIBLE
            checkBox.isChecked = isSelected
            moreOptionsButton.visibility = View.INVISIBLE
            cardView?.setCardBackgroundColor(
                if (isSelected) getSelectionBackgroundColor(context)
                else getDefaultCardBackgroundColor(context)
            )
            titleTextView.setTextColor(getDefaultTitleColor(context))
        } else {
            checkBox.visibility = View.GONE
            checkBox.isChecked = false
            moreOptionsButton.visibility = View.VISIBLE
            cardView?.setCardBackgroundColor(
                if (isThisSongCurrentlyPlaying) getPlayingCardBackgroundColor(context)
                else getDefaultCardBackgroundColor(context)
            )
            titleTextView.setTextColor(
                if (isThisSongCurrentlyPlaying) getPlayingTitleColor(context)
                else getDefaultTitleColor(context)
            )
        }

        // Klik listener-ları (dəyişiklik yoxdur)
        holder.itemView.setOnClickListener {
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition == RecyclerView.NO_POSITION) return@setOnClickListener
            val musicItem = musicList.getOrNull(currentPosition) ?: return@setOnClickListener
            if (isSelectionModeEnabled) {
                toggleSelection(currentPosition)
            } else {
                onItemClick(musicItem)
            }
        }
        holder.itemView.setOnLongClickListener {
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition == RecyclerView.NO_POSITION) return@setOnLongClickListener false
            if (!isSelectionModeEnabled) {
                enableSelectionMode(currentPosition)
            } else {
                toggleSelection(currentPosition)
            }
            true
        }
        checkBox.setOnClickListener {
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition != RecyclerView.NO_POSITION && isSelectionModeEnabled) {
                toggleSelection(currentPosition)
            }
        }
        moreOptionsButton.setOnClickListener { view ->
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition != RecyclerView.NO_POSITION && !isSelectionModeEnabled) {
                musicList.getOrNull(currentPosition)?.let { musicItem ->
                    onMoreOptionsClick(musicItem, view)
                }
            }
        }
    }

    override fun getItemCount(): Int {
        return musicList.size
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateList(newList: List<Music>) {
        val wasInSelectionMode = isSelectionModeEnabled
        if (wasInSelectionMode) {
            exitSelectionModeInternal()
        }
        this.musicList = newList
        notifyDataSetChanged()
        Log.d(TAG, "Adapter list updated with ${newList.size} items. Selection mode was: $wasInSelectionMode, is now: $isSelectionModeEnabled")
    }

    fun updatePlaybackState(playingSongId: Long?, isPlaying: Boolean) {
        val oldPlayingId = currentPlayingSongIdInternal
        val oldIsPlaying = isSongCurrentlyPlayingState

        if (oldPlayingId == playingSongId && oldIsPlaying == isPlaying) {
            return
        }
        Log.i(TAG, "updatePlaybackState: New state - playingSongId=$playingSongId, isPlaying=$isPlaying. Old state - oldPlayingId=$oldPlayingId, oldIsPlaying=$oldIsPlaying")

        currentPlayingSongIdInternal = playingSongId
        isSongCurrentlyPlayingState = isPlaying

        val positionsToUpdate = mutableSetOf<Int>()
        oldPlayingId?.let { id ->
            musicList.indexOfFirst { it.id == id }.takeIf { it != -1 }?.let { positionsToUpdate.add(it) }
        }
        currentPlayingSongIdInternal?.let { id ->
            musicList.indexOfFirst { it.id == id }.takeIf { it != -1 }?.let { positionsToUpdate.add(it) }
        }
        positionsToUpdate.forEach { position ->
            Log.d(TAG, "updatePlaybackState: Notifying change for item at position $position")
            notifyItemChanged(position)
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun enableSelectionMode(startPosition: Int) {
        if (!isSelectionModeEnabled && startPosition != RecyclerView.NO_POSITION) {
            isSelectionModeEnabled = true
            selectedItems.clear()
            toggleSelection(startPosition)
            onEnterSelectionMode()
            notifyDataSetChanged()
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun exitSelectionMode() {
        if (isSelectionModeEnabled) {
            isSelectionModeEnabled = false
            selectedItems.clear()
            onExitSelectionMode()
            onSelectionCountChanged(0)
            notifyDataSetChanged()
        }
    }

    private fun exitSelectionModeInternal() {
        if (isSelectionModeEnabled) {
            isSelectionModeEnabled = false
            selectedItems.clear()
            onExitSelectionMode()
            onSelectionCountChanged(0)
        }
    }

    fun toggleSelection(position: Int) {
        if (position == RecyclerView.NO_POSITION || !isSelectionModeEnabled) return

        val songId = musicList.getOrNull(position)?.id ?: return
        if (selectedItems.contains(songId)) {
            selectedItems.remove(songId)
        } else {
            selectedItems.add(songId)
        }
        onSelectionCountChanged(selectedItems.size)
        notifyItemChanged(position)
    }

    fun getSelectedMusicItems(): List<Music> {
        return musicList.filter { selectedItems.contains(it.id) }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun selectAllItems() {
        if (musicList.isEmpty()) return
        if (!isSelectionModeEnabled) {
            enableSelectionMode(0)
        }
        selectedItems.clear()
        musicList.forEach { selectedItems.add(it.id) }
        onSelectionCountChanged(selectedItems.size)
        notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun deselectAllItems() {
        if (isSelectionModeEnabled && selectedItems.isNotEmpty()) {
            selectedItems.clear()
            onSelectionCountChanged(0)
            notifyDataSetChanged()
        }
    }

    @SuppressLint("ResourceType")
    private fun getThemeColor(context: Context, @AttrRes attrRes: Int): Int {
        val typedValue = TypedValue()
        return if (context.theme.resolveAttribute(attrRes, typedValue, true)) {
            typedValue.data
        } else {
            Log.w(TAG, "Could not resolve theme attribute color for attrRes ID: $attrRes. Defaulting to Color.GRAY.")
            Color.GRAY
        }
    }

    private fun getDefaultCardBackgroundColor(context: Context): Int {
        return Color.TRANSPARENT
    }

    private fun getPlayingCardBackgroundColor(context: Context): Int {
        if (playingCardBackgroundColor == null) {
            playingCardBackgroundColor = getThemeColor(context, com.google.android.material.R.attr.colorPrimaryContainer)
        }
        return playingCardBackgroundColor ?: getThemeColor(context, com.google.android.material.R.attr.colorSecondaryContainer)
    }

    private fun getSelectionBackgroundColor(context: Context): Int {
        if (selectionCardBackgroundColor == null) {
            try {
                selectionCardBackgroundColor = ContextCompat.getColor(context, R.color.selected_item_background)
            } catch (e: Exception) {
                Log.e(TAG, "Error resolving R.color.selected_item_background. Using theme attribute.", e)
                selectionCardBackgroundColor = getThemeColor(context, com.google.android.material.R.attr.colorSurfaceContainerHighest)
            }
        }
        return selectionCardBackgroundColor ?: Color.LTGRAY
    }

    private fun getDefaultTitleColor(context: Context): Int {
        if (defaultTitleColor == null) {
            defaultTitleColor = getThemeColor(context, com.google.android.material.R.attr.colorOnSurface)
        }
        return defaultTitleColor ?: Color.BLACK
    }

    private fun getPlayingTitleColor(context: Context): Int {
        if (playingTitleColor == null) {
            playingTitleColor = getThemeColor(context, com.google.android.material.R.attr.colorPrimary)
        }
        return playingTitleColor ?: getThemeColor(context, com.google.android.material.R.attr.colorPrimary)
    }
}