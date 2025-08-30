package com.ruhidjavadoff.sadmusiqialar.utils

import android.content.Intent
import android.net.Uri
import android.os.Parcelable // Uri siyahısı üçün
import android.util.Log
import android.view.View
import androidx.appcompat.app.AlertDialog // Təsdiq dialoqu üçün
import androidx.fragment.app.FragmentManager
import com.ruhidjavadoff.sadmusiqialar.MainActivity
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.databinding.ActivityMainBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.ActionModeToolbarCustomBinding
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.HomeFragment
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel
import java.util.ArrayList // Uri siyahısı üçün

class ActionModeController(
    private val activity: MainActivity,
    private val binding: ActivityMainBinding,
    private val actionModeBinding: ActionModeToolbarCustomBinding,
    private val viewModel: MainViewModel,
    private val fragmentManager: FragmentManager
) {
    private val TAG = "ActionModeController"
    var isActive: Boolean = false
        private set

    init {
        setupClickListeners()
    }

    fun startActionMode(selectedCount: Int) {
        Log.i(TAG, "startActionMode: BAŞLADI. Seçilmiş sayı: $selectedCount, isActive (əvvəl): $isActive")
        if (!isActive) {
            isActive = true
            Log.i(TAG, "startActionMode: Action Mode aktivləşdirildi (isActive = true).")
            binding.mainHeader.root.visibility = View.GONE
            binding.actionModeHeader.root.visibility = View.VISIBLE
            Log.i(TAG, "startActionMode: Toolbar görünürlükləri dəyişdirildi.")
            updateTitle(selectedCount)
        } else {
            Log.i(TAG, "startActionMode: Çağırıldı, amma Action Mode onsuz da aktivdir.")
            updateTitle(selectedCount)
        }
        Log.i(TAG, "startActionMode: TAMAMLANDI.")
    }

    fun finishActionMode() {
        Log.i(TAG, "finishActionMode: BAŞLADI. isActive (əvvəl): $isActive")
        if (!isActive) {
            Log.d(TAG, "finishActionMode: Action Mode onsuz da aktiv deyil.")
            return
        }
        isActive = false
        Log.i(TAG, "finishActionMode: Action Mode deaktivləşdirildi (isActive = false).")
        binding.actionModeHeader.root.visibility = View.GONE
        binding.mainHeader.root.visibility = View.VISIBLE
        Log.i(TAG, "finishActionMode: Toolbar görünürlükləri dəyişdirildi.")
        // Normal toolbar-ın yenidən aktivləşdirilməsi MainActivity-də edilir
        Log.i(TAG, "finishActionMode: TAMAMLANDI.")
    }

    fun updateTitle(selectedCount: Int) {
        if (isActive) {
            Log.d(TAG, "updateTitle: Çağırıldı. Seçilmiş sayı: $selectedCount.")
            if (selectedCount > 0) {
                actionModeBinding.txtSelectCount.text = "($selectedCount)"
                actionModeBinding.txtSelectCount.visibility = View.VISIBLE
            } else {
                actionModeBinding.txtSelectCount.visibility = View.GONE
                // Əgər son element də seçimdən çıxarılarsa, action mode avtomatik bağlansın
                // finishActionMode() // Bu, adapterdəki toggleSelection-dan sonra çağırılmalıdır
            }
        }
    }

    private fun setupClickListeners() {
        Log.d(TAG, "setupClickListeners: Dinləyicilər təyin edilir...")
        actionModeBinding.btnActionModeClose.setOnClickListener {
            Log.i(TAG, "Action Mode Click: Bağla (X) düyməsi basıldı.")
            val currentFragment = fragmentManager.findFragmentById(R.id.nav_host_fragment_container)
            if (currentFragment is HomeFragment && currentFragment.isSelectionModeActive()) {
                currentFragment.exitSelectionModeFromAdapter()
            } else {
                finishActionMode()
            }
        }
        actionModeBinding.btnActionModeSelectAll.setOnClickListener { handleButtonClick(R.id.btn_action_mode_select_all) }
        actionModeBinding.btnActionModeDelete.setOnClickListener { handleButtonClick(R.id.btn_action_mode_delete) }
        actionModeBinding.btnActionModeShare.setOnClickListener { handleButtonClick(R.id.btn_action_mode_share) }
        actionModeBinding.btnActionModeAddFavorites.setOnClickListener { handleButtonClick(R.id.btn_action_mode_add_favorites) }
        Log.d(TAG, "setupClickListeners: Dinləyicilər təyin edildi.")
    }

    private fun handleButtonClick(buttonId: Int) {
        Log.d(TAG, "handleButtonClick: Düymə ID: $buttonId")
        val currentFragment = fragmentManager.findFragmentById(R.id.nav_host_fragment_container)
        if (currentFragment is HomeFragment) {
            val adapter = currentFragment.getMusicListManager().getAdapter()
            val selectedMusic = adapter.getSelectedMusicItems()
            val allMusic = adapter.musicList // Adapterdəki bütün mahnıların siyahısı

            when (buttonId) {
                R.id.btn_action_mode_select_all -> {
                    // YENİ: Hamısını Seç / Seçimi Ləğv Et məntiqi
                    if (selectedMusic.size == allMusic.size) {
                        // Əgər hamısı seçilibsə, seçimi ləğv et
                        Log.d(TAG, "Action Mode Click: Seçimi Ləğv Et")
                        adapter.deselectAllItems() // Bu metod adapterdə yaradılmalıdır
                    } else {
                        // Əks halda, hamısını seç
                        Log.d(TAG, "Action Mode Click: Hamısını Seç")
                        adapter.selectAllItems()
                    }
                    updateTitle(adapter.selectedItems.size) // Sayı yeniləyirik
                }
                R.id.btn_action_mode_add_favorites -> {
                    if (selectedMusic.isNotEmpty()) {
                        Log.d(TAG, "Action Mode Click: Sevimlilərə Əlavə Et (${selectedMusic.size})")
                        selectedMusic.forEach { viewModel.toggleFavoriteStatus(it.id, true) }
                        currentFragment.exitSelectionModeFromAdapter() // Action Mode-u bitirir
                    } else { Log.w(TAG, "Action Mode Click: Sevimlilərə Əlavə Et üçün element yoxdur") }
                }
                R.id.btn_action_mode_share -> {
                    // YENİ: Çoxlu Paylaşma məntiqi
                    if (selectedMusic.isNotEmpty()) {
                        Log.d(TAG, "Action Mode Click: Paylaş (${selectedMusic.size})")
                        val urisToShare = ArrayList<Parcelable>() // Uri Parcelable olduğu üçün Parcelable istifadə edirik
                        selectedMusic.forEach { urisToShare.add(it.contentUri) }

                        val shareIntent = Intent().apply {
                            action = Intent.ACTION_SEND_MULTIPLE
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, urisToShare)
                            type = "audio/*"
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            activity.startActivity(Intent.createChooser(shareIntent, activity.getString(R.string.share_songs_via))) // strings.xml-ə əlavə edin
                        } catch (e: Exception) {
                            Log.e(TAG, "Çoxlu paylaşma xətası", e)
                            // İstifadəçiyə mesaj göstər
                        }
                        currentFragment.exitSelectionModeFromAdapter() // Action Mode-u bitirir
                    } else { Log.w(TAG, "Action Mode Click: Paylaş üçün element yoxdur") }
                }
                R.id.btn_action_mode_delete -> {
                    // YENİ: Çoxlu Silmə məntiqi
                    if (selectedMusic.isNotEmpty()) {
                        Log.d(TAG, "Action Mode Click: Sil (${selectedMusic.size})")
                        // Təsdiq dialoqu göstər
                        AlertDialog.Builder(activity)
                            .setTitle(activity.getString(R.string.delete_multiple_confirmation_title)) // strings.xml-ə əlavə edin
                            .setMessage(activity.getString(R.string.delete_multiple_confirmation_message, selectedMusic.size)) // strings.xml-ə əlavə edin
                            .setPositiveButton(R.string.action_delete) { dialog, _ ->
                                Log.d(TAG, "Çoxlu silmə təsdiqləndi. ${selectedMusic.size} mahnı silinir...")
                                viewModel.deleteMultipleSongs(selectedMusic) // Bu metod ViewModel-də yaradılmalıdır
                                // Silmə əməliyyatı bitdikdən sonra rejimi bağlamaq ViewModel-in məsuliyyəti ola bilər
                                // və ya burada birbaşa çağırıla bilər (əgər silmə ani deyilsə, gözləmək lazım ola bilər)
                                currentFragment.exitSelectionModeFromAdapter()
                                dialog.dismiss()
                            }
                            .setNegativeButton(R.string.action_cancel) { dialog, _ ->
                                Log.d(TAG, "Çoxlu silmə ləğv edildi.")
                                dialog.dismiss()
                            }
                            .show()
                    } else { Log.w(TAG, "Action Mode Click: Sil üçün element yoxdur") }
                }
            }
        } else {
            Log.w(TAG, "handleButtonClick: HomeFragment tapılmadı.")
        }
    }
}
