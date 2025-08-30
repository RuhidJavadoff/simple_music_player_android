package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible // isVisible extension funksiyası üçün
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import com.ruhidjavadoff.sadmusiqialar.R
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import com.ruhidjavadoff.sadmusiqialar.adapter.AlbumAdapter
// fragment_albums.xml üçün avtomatik yaradılmış ViewBinding sinfi
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentAlbumsBinding
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel
import kotlinx.coroutines.launch


class AlbumsFragment : Fragment() {

    private val TAG = "AlbumsFragment"

    // ViewBinding
    private var _binding: FragmentAlbumsBinding? = null
    private val binding get() = _binding!!

    // Paylaşılan ViewModel
    private val viewModel: MainViewModel by activityViewModels()

    // Adapter
    private lateinit var albumAdapter: AlbumAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAlbumsBinding.inflate(inflater, container, false)
        Log.d(TAG, "onCreateView: Layout inflated.")
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated called.")

        setupRecyclerView() // RecyclerView-i qururuq
        observeViewModel()  // ViewModel-i izləyirik

        // Albomları yükləmək üçün ViewModel-ə müraciət edirik
        // Bu, ViewModel-dəki loadAlbums() funksiyasını çağıracaq.
        Log.d(TAG, "Requesting album list load from ViewModel.")
        viewModel.loadAlbums()
    }

    private fun setupRecyclerView() {
        // Adapteri boş siyahı və klik üçün lambda ilə yaradırıq
        albumAdapter = AlbumAdapter(emptyList()) { clickedAlbum ->
            Log.d(TAG, "Album clicked: ${clickedAlbum.title} (ID: ${clickedAlbum.id})")
            val albumDetailFragment = AlbumDetailFragment.newInstance(clickedAlbum.id)
            parentFragmentManager.beginTransaction() // və ya childFragmentManager, əgər uyğundursa
                .replace(R.id.nav_host_fragment_container, albumDetailFragment) // nav_host_fragment_container MainActivity-dəki ID olmalıdır
                .addToBackStack(null) // Geri qayıtmaq üçün
                .commit()
        }

        binding.albumsRecyclerView.apply {
            adapter = albumAdapter
            // fragment_albums.xml-də təyin etdiyimiz kimi GridLayoutManager istifadə edirik
            layoutManager = GridLayoutManager(requireContext(), 2) // Sütun sayı = 2
            // setHasFixedSize(true) // Əgər element ölçüləri dəyişmirsə
        }
        Log.d(TAG, "RecyclerView setup complete.")
    }

    private fun observeViewModel() {
        Log.d(TAG, "Observing ViewModel states.")
        // Fragment-in görünüşünün lifecycle-ına bağlanırıq
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {

                // Albom siyahısını izləyirik
                launch {
                    viewModel.albumList.collect { albums ->
                        Log.d(TAG, "Observed album list update: ${albums.size} albums.")
                        albumAdapter.updateList(albums) // Adapterin siyahısını yeniləyirik
                    }
                }

                // Albomların yüklənmə vəziyyətini izləyirik
                launch {
                    // Əgər ViewModel-də isAlbumsLoading adlı ayrıca StateFlow yaratmışdıqsa, onu istifadə edirik
                    viewModel.isAlbumsLoading.collect { isLoading ->
                        // Və ya ümumi isLoading istifadə ediriksə: viewModel.isLoading.collect { isLoading ->
                        Log.d(TAG, "Observed albums loading state: $isLoading")
                        binding.albumsLoadingIndicator.isVisible = isLoading // ProgressBar-ı göstər/gizlə
                        // Yükləmə bitdikdə RecyclerView-i göstər (əgər əvvəl gizlədilmişdisə)
                        // Bu məntiq daha mürəkkəb ola bilər (məsələn, siyahı boşdursa fərqli görünüş)
                        // binding.albumsRecyclerView.isVisible = !isLoading || albumAdapter.itemCount > 0
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Log.d(TAG, "onDestroyView: Cleaning up binding.")
        // Binding obyektini təmizləyirik
        _binding = null
    }
}