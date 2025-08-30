package com.ruhidjavadoff.sadmusiqialar.utils

import android.content.Context
import android.util.Log
import android.view.View // onMoreOptionsClick üçün View importu
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ruhidjavadoff.sadmusiqialar.adapter.MusicAdapter
import com.ruhidjavadoff.sadmusiqialar.data.Music

// RecyclerView və onun adapterini idarə etmək üçün köməkçi sinif
class MusicListManager(
    private val context: Context,
    private val recyclerView: RecyclerView,
    private val onItemClick: (music: Music) -> Unit,
    private val onMoreOptionsClick: (music: Music, anchorView: View) -> Unit,
    // YENİ: Çoxlu seçim callback-lərini konstruktora əlavə edirik
    private val onEnterSelectionMode: () -> Unit,
    private val onExitSelectionMode: () -> Unit,
    private val onSelectionCountChanged: (count: Int) -> Unit
) {
    private val TAG = "MusicListManager"
    private lateinit var musicAdapter: MusicAdapter

    init {
        setupRecyclerView()
        Log.d(TAG, "MusicListManager yaradıldı və RecyclerView tənzimləndi.")
    }

    // RecyclerView-i ilkin tənzimləmək üçün daxili metod
    private fun setupRecyclerView() {
        // MusicAdapter-i yaradarkən bütün lazımi callback-ləri ötürürük
        musicAdapter = MusicAdapter(
            musicList = emptyList(), // Başlanğıcda boş siyahı ilə
            onItemClick = onItemClick,
            onMoreOptionsClick = onMoreOptionsClick,
            // YENİ: Çoxlu seçim callback-lərini adapterə ötürürük
            onEnterSelectionMode = onEnterSelectionMode,
            onExitSelectionMode = onExitSelectionMode,
            onSelectionCountChanged = onSelectionCountChanged
        )
        recyclerView.apply {
            adapter = musicAdapter
            layoutManager = LinearLayoutManager(context)
            setHasFixedSize(true) // Performans üçün yaxşıdır
        }
    }

    // Siyahını yeniləmək üçün xarici metod
    fun submitList(newList: List<Music>) {
        Log.d(TAG, "submitList çağırıldı: ${newList.size} element.")
        musicAdapter.updateList(newList) // Adapterin daxili update metodunu çağır
    }

    // Adapterə birbaşa müraciət etmək üçün metod (lazım olarsa, məsələn, seçim rejimini idarə etmək üçün)
    fun getAdapter(): MusicAdapter {
        return musicAdapter
    }
}
