package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.adapter.MusicAdapter // MusicAdapter importu
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentAlbumDetailBinding
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel
import kotlinx.coroutines.launch

// SongOptionsBottomSheetFragment üçün listener-i implement edirik
class AlbumDetailFragment : Fragment(), SongOptionsBottomSheetFragment.SongOptionListener {

    private val TAG = "AlbumDetailFragment"

    private var _binding: FragmentAlbumDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var songAdapter: MusicAdapter // Mahnı siyahısı üçün adapter

    companion object {
        private const val ARG_ALBUM_ID = "album_id"

        fun newInstance(albumId: Long): AlbumDetailFragment {
            val fragment = AlbumDetailFragment()
            val args = Bundle().apply {
                putLong(ARG_ALBUM_ID, albumId)
            }
            fragment.arguments = args
            return fragment
        }
    }

    private var currentAlbumId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            currentAlbumId = it.getLong(ARG_ALBUM_ID)
        }
        Log.d(TAG, "onCreate: Received Album ID: $currentAlbumId")
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAlbumDetailBinding.inflate(inflater, container, false)
        Log.d(TAG, "onCreateView: Layout inflated.")
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated: Album ID: $currentAlbumId")

        setupRecyclerView()
        observeViewModel()

        Log.d(TAG, "Requesting details and songs for album ID: $currentAlbumId")
        viewModel.loadAlbumDetailsAndSongs(currentAlbumId)
    }

    private fun setupRecyclerView() {
        // DÜZƏLİŞ: MusicAdapter-i düzgün parametrlərlə yaradırıq
        songAdapter = MusicAdapter(
            musicList = emptyList<Music>(),
            onItemClick = { clickedSong ->
                Log.d(TAG, "Song clicked in AlbumDetail: ${clickedSong.title}")
                val songsOfThisAlbum = viewModel.albumDetailSongs.value
                if (songsOfThisAlbum.isNotEmpty()) {
                    viewModel.playSpecificTrackFromList(clickedSong, songsOfThisAlbum)
                } else {
                    Log.w(TAG, "Cannot play track, album songs list is empty.")
                }
            },
            onMoreOptionsClick = { clickedMusic, _ ->
                Log.d(TAG, "More options clicked for (in AlbumDetail): ${clickedMusic.title}")
                val isFavorite = viewModel.isFavorite(clickedMusic.id)
                val songOptionsBottomSheet = SongOptionsBottomSheetFragment.newInstance(clickedMusic, isFavorite)
                songOptionsBottomSheet.show(childFragmentManager, SongOptionsBottomSheetFragment.TAG)
            },
            // YENİ: Çoxlu seçim üçün boş callback-lər ötürürük
            // AlbumDetailFragment-də çoxlu seçim məntiqi hələlik yoxdur,
            // amma adapter bunu gözləyir.
            onEnterSelectionMode = {
                Log.d(TAG, "AlbumDetail: Selection mode entered (no action defined yet).")
                // TODO: Əgər AlbumDetail-də çoxlu seçim rejimi üçün UI dəyişikliyi lazımdırsa, burada edin
            },
            onExitSelectionMode = {
                Log.d(TAG, "AlbumDetail: Selection mode exited (no action defined yet).")
                // TODO: Əgər AlbumDetail-də çoxlu seçim rejimi üçün UI dəyişikliyi lazımdırsa, burada edin
            },
            onSelectionCountChanged = { count ->
                Log.d(TAG, "AlbumDetail: Selection count changed: $count (no action defined yet).")
                // TODO: Əgər AlbumDetail-də seçilmiş element sayını göstərmək lazımdırsa, burada edin
            }
        )
        binding.rvAlbumSongs.apply {
            adapter = songAdapter
            layoutManager = LinearLayoutManager(requireContext())
        }
        Log.d(TAG, "Song RecyclerView setup complete.")
    }

    private fun observeViewModel() {
        Log.d(TAG, "Observing ViewModel for Album Details.")
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.currentAlbumDetails.collect { album ->
                        album?.let {
                            Log.d(TAG, "Updating album details UI for: ${it.title}")
                            binding.txtAlbumDetailTitle.text = it.title
                            binding.txtAlbumDetailArtist.text = it.artistName
                            binding.txtAlbumDetailInfo.text = getString(R.string.album_info_songs, it.numberOfSongs) // strings.xml-ə əlavə edin

                            Glide.with(requireContext())
                                .load(it.artUri) // Album obyektindən gələn artUri
                                .placeholder(R.drawable.ic_albom)
                                .error(R.drawable.ic_albom)
                                .centerCrop()
                                .into(binding.imgAlbumDetailArt)
                        }
                    }
                }
                launch {
                    viewModel.albumDetailSongs.collect { songs ->
                        Log.d(TAG, "Observed album songs list: ${songs.size} songs.")
                        songAdapter.updateList(songs) // Mahnı adapterini yeniləyirik
                    }
                }
                launch {
                    viewModel.isAlbumDetailLoading.collect { isLoading ->
                        Log.d(TAG, "Album detail loading state: $isLoading")
                        // TODO: fragment_album_detail.xml-ə ProgressBar əlavə edib burada görünürlüyünü idarə edin
                        // binding.albumDetailProgressBar.isVisible = isLoading
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Log.d(TAG, "onDestroyView: Cleaning up binding.")
        _binding = null
    }

    // --- SongOptionListener Metodlarının Implementasiyası ---
    override fun onDeleteClicked(song: Music) {
        Log.d(TAG, "Delete clicked (from AlbumDetail) for: ${song.title}")
        // TODO: Silmə üçün təsdiq dialoqu göstər + ViewModel-də silmə funksiyasını çağır
        // viewModel.deleteSong(song)
        // Silindikdən sonra bu albomun mahnı siyahısını yeniləmək üçün:
        // viewModel.loadAlbumDetailsAndSongs(currentAlbumId)
    }

    override fun onShareClicked(song: Music) {
        Log.d(TAG, "Share clicked (from AlbumDetail) for: ${song.title}")
        // TODO: Mahnını paylaşmaq üçün Intent yarat və başlat
    }

    override fun onSetAsRingtoneClicked(song: Music) {
        Log.d(TAG, "Set as Ringtone clicked (from AlbumDetail) for: ${song.title}")
        // TODO: Zəng səsi etmək üçün məntiq (HomeFragment-dəki kimi)
    }

    override fun onToggleFavoriteClicked(song: Music, newFavoriteState: Boolean) {
        Log.d(TAG, "Toggle Favorite clicked (from AlbumDetail) for: ${song.title}, new state: $newFavoriteState")
        viewModel.toggleFavoriteStatus(song.id, newFavoriteState)
        // Favorit statusu dəyişdikdən sonra bu albomun mahnı siyahısını yeniləmək lazım ola bilər
        // (əgər favoritlər bu siyahıya təsir edirsə və ya ikonlar dəyişirsə)
        // viewModel.loadAlbumDetailsAndSongs(currentAlbumId) // Və ya adapter.notifyDataSetChanged()
    }
    // --- SongOptionListener Metodları BİTDİ ---
}
