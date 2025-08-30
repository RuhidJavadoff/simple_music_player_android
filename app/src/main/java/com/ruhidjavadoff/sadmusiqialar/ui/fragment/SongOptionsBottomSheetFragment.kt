package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.content.Context
import android.os.Build // <-- YENİ: Build sinfi üçün import
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.ruhidjavadoff.sadmusiqialar.R // R sinfini import edin
import com.ruhidjavadoff.sadmusiqialar.data.Music // Music Parcelable olmalıdır
import com.ruhidjavadoff.sadmusiqialar.databinding.BottomSheetSongOptionsBinding

class SongOptionsBottomSheetFragment : BottomSheetDialogFragment() {

    private val TAG = "SongOptionsBottomSheet"
    private var _binding: BottomSheetSongOptionsBinding? = null
    private val binding get() = _binding!!

    private var currentSong: Music? = null
    private var isCurrentlyFavorite: Boolean = false

    interface SongOptionListener {
        fun onDeleteClicked(song: Music)
        fun onShareClicked(song: Music)
        fun onSetAsRingtoneClicked(song: Music)
        fun onToggleFavoriteClicked(song: Music, newFavoriteState: Boolean)
    }
    private var listener: SongOptionListener? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = parentFragment as? SongOptionListener ?: context as? SongOptionListener
        if (listener == null) {
            Log.w(TAG, "Host (Activity or Parent Fragment) must implement SongOptionListener")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            // Build.VERSION.SDK_INT və Build.VERSION_CODES.TIRAMISU indi tanınmalıdır
            currentSong = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                it.getParcelable(ARG_SONG, Music::class.java)
            } else {
                @Suppress("DEPRECATION")
                it.getParcelable(ARG_SONG)
            }
            isCurrentlyFavorite = it.getBoolean(ARG_IS_FAVORITE)
            if (currentSong == null) {
                Log.e(TAG, "Mahnı məlumatı (currentSong) argumentlərdən alına bilmədi!")
                dismiss()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetSongOptionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        currentSong?.let { song ->
            setupFavoriteButton(song) // Favorit düyməsinin ilkin vəziyyətini qur
            setupClickListeners(song) // Klik dinləyicilərini qur
        } ?: dismiss()
    }

    private fun setupFavoriteButton(song: Music) {
        if (isCurrentlyFavorite) {
            binding.btnOptionAddToFavorites.setImageResource(R.drawable.ic_favorite_filled)
            binding.btnOptionAddToFavorites.contentDescription = getString(R.string.action_remove_from_favorites)
        } else {
            binding.btnOptionAddToFavorites.setImageResource(R.drawable.ic_favorite_border)
            binding.btnOptionAddToFavorites.contentDescription = getString(R.string.action_add_to_favorites)
        }
    }

    private fun setupClickListeners(song: Music) {
        binding.btnOptionAddToFavorites.setOnClickListener {
            listener?.onToggleFavoriteClicked(song, !isCurrentlyFavorite)
            dismiss()
        }
        binding.btnOptionShare.setOnClickListener {
            listener?.onShareClicked(song)
            dismiss()
        }
        binding.btnOptionSetRingtone.setOnClickListener {
            listener?.onSetAsRingtoneClicked(song)
            dismiss()
        }
        binding.btnOptionDelete.setOnClickListener {
            listener?.onDeleteClicked(song)
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    companion object {
        const val TAG = "SongOptionsBottomSheet"
        private const val ARG_SONG = "arg_song"
        private const val ARG_IS_FAVORITE = "arg_is_favorite"

        fun newInstance(song: Music, isFavorite: Boolean): SongOptionsBottomSheetFragment {
            val args = Bundle().apply {
                putParcelable(ARG_SONG, song) // Music Parcelable olmalıdır
                putBoolean(ARG_IS_FAVORITE, isFavorite)
            }
            val fragment = SongOptionsBottomSheetFragment()
            fragment.arguments = args
            return fragment
        }
    }
}