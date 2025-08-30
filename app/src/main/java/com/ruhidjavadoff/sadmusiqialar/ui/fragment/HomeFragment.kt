package com.ruhidjavadoff.sadmusiqialar.ui.fragment

import android.content.ActivityNotFoundException
import android.content.ContentValues
// import android.content.Context
// import android.content.DialogInterface
import android.content.Intent
// import android.content.IntentSender
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.databinding.FragmentHomeBinding
import com.ruhidjavadoff.sadmusiqialar.utils.MusicListManager
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import android.media.MediaScannerConnection
import com.ruhidjavadoff.sadmusiqialar.MainActivity // MainActivity üçün import
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper // YENİ IMPORT

class HomeFragment : Fragment(), SongOptionsBottomSheetFragment.SongOptionListener {

    private val TAG = "HomeFragment" // Log üçün TAG

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var musicListManager: MusicListManager

    private lateinit var requestWriteSettingsLauncher: ActivityResultLauncher<Intent>
    private var pendingRingtoneSong: Music? = null

    // YENİ: Albom şəkli ayarının son vəziyyətini saxlamaq üçün dəyişən
    private var currentShowAlbumArtSetting: Boolean? = null

    fun getMusicListManager(): MusicListManager {
        if (::musicListManager.isInitialized) {
            return musicListManager
        } else {
            throw IllegalStateException("MusicListManager is not initialized yet.")
        }
    }

    private val deleteConfirmationLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == AppCompatActivity.RESULT_OK) {
            Log.i(TAG, "deleteConfirmationLauncher: İstifadəçi MediaStore silmə təsdiqini verdi.")
            viewModel.confirmDeletionSuccess()
            Toast.makeText(requireContext(), "Silmə təsdiqləndi, siyahı yenilənir...", Toast.LENGTH_SHORT).show()
        } else {
            Log.w(TAG, "deleteConfirmationLauncher: İstifadəçi MediaStore silmə təsdiqini ləğv etdi və ya xəta baş verdi. ResultCode: ${result.resultCode}")
            Toast.makeText(requireContext(), "Mahnı silinmədi (istifadəçi ləğv etdi/xəta).", Toast.LENGTH_SHORT).show()
        }
    }

    private val onBackPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (::musicListManager.isInitialized && musicListManager.getAdapter().isSelectionModeEnabled) {
                Log.d(TAG, "Geri düyməsi basıldı: Seçim rejimi ləğv edilir.")
                musicListManager.getAdapter().exitSelectionMode()
            } else {
                Log.d(TAG, "Geri düyməsi basıldı: Normal davranış.")
                isEnabled = false
                activity?.onBackPressedDispatcher?.onBackPressed()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        requestWriteSettingsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            Log.d(TAG, "ActivityResultLauncher (Write Settings): Ayarlar ekranından qayıtdıldı.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (Settings.System.canWrite(requireContext())) {
                    Log.i(TAG, "ActivityResultLauncher (Write Settings): İcazə indi VERİLİB.")
                    pendingRingtoneSong?.let { song -> setSongAsRingtone(song) }
                } else {
                    Log.w(TAG, "ActivityResultLauncher (Write Settings): İcazə HƏLƏ DƏ VERİLMƏYİB.")
                    Toast.makeText(requireContext(), getString(R.string.write_settings_permission_denied), Toast.LENGTH_SHORT).show()
                }
            }
            pendingRingtoneSong = null
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        Log.d(TAG, "onCreateView çağırıldı.")
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d(TAG, "onViewCreated çağırıldı.")
        setupMusicList()
        observeViewModel()
        // İlkin ayar vəziyyətini alaq
        currentShowAlbumArtSetting = PrefsHelper.getShowAlbumArtInList(requireContext())
    }

    // YENİ: onResume metodu
    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume çağırıldı.")
        // Albom şəkli göstərmə ayarını yoxla
        val newShowAlbumArtSetting = PrefsHelper.getShowAlbumArtInList(requireContext())

        // Yalnız musicListManager başladıqdan sonra və ayar həqiqətən dəyişibsə adapteri yenilə
        if (::musicListManager.isInitialized) {
            if (currentShowAlbumArtSetting == null || currentShowAlbumArtSetting != newShowAlbumArtSetting) {
                Log.i(TAG, "Albom şəkli göstərmə ayarı dəyişdi (əvvəl: $currentShowAlbumArtSetting, indi: $newShowAlbumArtSetting). Siyahı yenilənir.")
                currentShowAlbumArtSetting = newShowAlbumArtSetting
                // MusicListManager vasitəsilə adapterə müraciət edirik
                musicListManager.getAdapter().notifyDataSetChanged()
            } else {
                Log.d(TAG, "Albom şəkli göstərmə ayarı dəyişməyib. Siyahı yenilənmir.")
            }
        } else {
            // Hələ musicListManager hazır deyilsə, ayarı yeniləyək ki, onViewCreated-də düzgün istifadə olunsun
            currentShowAlbumArtSetting = newShowAlbumArtSetting
        }
    }

    private fun setupMusicList() {
        Log.d(TAG, "setupMusicList çağırılır.")
        // ... (setupMusicList metodunuzun qalan kodu olduğu kimi qalır)
        musicListManager = MusicListManager(
            context = requireContext(),
            recyclerView = binding.musicRecyclerView,
            onItemClick = { clickedMusic ->
                if (::musicListManager.isInitialized) {
                    val adapter = musicListManager.getAdapter()
                    if (adapter.isSelectionModeEnabled) {
                        val itemPosition = adapter.musicList.indexOfFirst { it.id == clickedMusic.id }
                        if (itemPosition != -1) {
                            adapter.toggleSelection(itemPosition)
                        } else {
                            Log.w(TAG, "onItemClick (selection mode): Could not find position for song ${clickedMusic.title}")
                        }
                    } else {
                        Log.d(TAG, "onItemClick: '${clickedMusic.title}' normal klikləndi. Tam ekran pleyer açılır...")
                        val currentDisplayedList = viewModel.musicList.value.ifEmpty {
                            Log.w(TAG, "onItemClick: musicList from ViewModel is empty, using originalMusicList as fallback.")
                            viewModel.originalMusicList.value
                        }
                        (activity as? MainActivity)?.openFullScreenPlayerAndPlay(clickedMusic, currentDisplayedList)
                    }
                } else {
                    Log.e(TAG, "onItemClick: MusicListManager not initialized!")
                }
            },
            onMoreOptionsClick = { clickedMusic, anchorView ->
                if (::musicListManager.isInitialized && !musicListManager.getAdapter().isSelectionModeEnabled) {
                    Log.d(TAG, "onMoreOptionsClick: '${clickedMusic.title}'")
                    val isFavorite = viewModel.isFavorite(clickedMusic.id)
                    val songOptionsBottomSheet = SongOptionsBottomSheetFragment.newInstance(clickedMusic, isFavorite)
                    songOptionsBottomSheet.show(childFragmentManager, SongOptionsBottomSheetFragment.TAG)
                }
            },
            onEnterSelectionMode = {
                Log.i(TAG, "CALLBACK: onEnterSelectionMode çağırıldı.")
                onBackPressedCallback.isEnabled = true
                (activity as? MainActivity)?.showActionMode(1)
            },
            onExitSelectionMode = {
                Log.i(TAG, "CALLBACK: onExitSelectionMode çağırıldı.")
                onBackPressedCallback.isEnabled = false
                (activity as? MainActivity)?.hideActionMode()
            },
            onSelectionCountChanged = { count ->
                Log.i(TAG, "CALLBACK: onSelectionCountChanged çağırıldı. Say: $count")
                (activity as? MainActivity)?.updateActionModeTitle(count)
            }
        )
        binding.musicRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.musicRecyclerView.setHasFixedSize(true)
    }

    private fun observeViewModel() {
        Log.d(TAG, "observeViewModel çağırılır.")
        // ... (observeViewModel metodunuzun qalan kodu olduğu kimi qalır)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Musiqi siyahısını izlə
                launch {
                    viewModel.musicList.collectLatest { musicItems ->
                        Log.i(TAG, "HomeFragment: viewModel.musicList.collect. Ölçü: ${musicItems.size}.")
                        if(::musicListManager.isInitialized) {
                            musicListManager.getAdapter().updateList(musicItems)
                        }
                    }
                }
                // Yükləmə statusunu izlə
                launch {
                    viewModel.isLoading.collect { isLoading ->
                        Log.d(TAG, "isLoading.collect: $isLoading")
                        binding.loadingIndicator.isVisible = isLoading
                        binding.musicRecyclerView.isVisible = !isLoading
                    }
                }
                // Tək mahnı silmə statusunu izlə
                launch {
                    viewModel.songDeletionStatus.collect { (success, songTitle) ->
                        if (songTitle != null) {
                            Log.d(TAG, "songDeletionStatus.collect: success=$success, songTitle=$songTitle")
                            val message = if (success) {
                                getString(R.string.delete_song_success, songTitle)
                            } else {
                                if (viewModel.deletionPendingIntent.replayCache.isEmpty() || viewModel.deletionPendingIntent.replayCache.firstOrNull() == null) {
                                    getString(R.string.delete_song_failed, songTitle)
                                } else { null }
                            }
                            message?.let { Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show() }
                            viewModel.resetDeletionStatus()
                        }
                    }
                }
                // Silmə təsdiqi üçün PendingIntent-i izlə
                launch {
                    viewModel.deletionPendingIntent.collect { intentSender ->
                        intentSender?.let {
                            Log.i(TAG, "deletionPendingIntent.collect: IntentSender alındı. Təsdiq başladılır...")
                            try {
                                deleteConfirmationLauncher.launch(IntentSenderRequest.Builder(it).build())
                            } catch (e: Exception) {
                                Log.e(TAG, "PendingIntent (delete) başladılarkən xəta", e)
                                Toast.makeText(requireContext(), "Silmə təsdiqi başlada bilmədi.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                // Çoxlu silmə nəticəsini izlə
                launch {
                    viewModel.multipleDeletionResult.collect { message ->
                        Log.i(TAG, "multipleDeletionResult.collect: Mesaj alındı - '$message'")
                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                    }
                }

                // Hazırda ifa olunan oflayn mahnını izlə
                launch {
                    viewModel.miniPlayerTrack.collectLatest { currentTrack ->
                        val isPlaying = viewModel.playbackManager?.isPlaying?.value ?: false
                        if (::musicListManager.isInitialized) {
                            Log.d(TAG, "Updating adapter playback state: Track ID = ${currentTrack?.id}, IsPlaying = $isPlaying")
                            musicListManager.getAdapter().updatePlaybackState(currentTrack?.id, isPlaying)
                        }
                    }
                }

                // Oflayn ifa vəziyyətini izlə
                viewModel.playbackManager?.isPlaying?.let { isPlayingFlow ->
                    launch {
                        isPlayingFlow.collectLatest { isPlaying ->
                            val currentTrackId = viewModel.miniPlayerTrack.value?.id
                            if (::musicListManager.isInitialized) {
                                Log.d(TAG, "Updating adapter playback state (from isPlayingFlow): Track ID = ${currentTrackId}, IsPlaying = $isPlaying")
                                musicListManager.getAdapter().updatePlaybackState(currentTrackId, isPlaying)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Log.d(TAG, "onDestroyView çağırıldı.")
        if (::musicListManager.isInitialized) {
            binding.musicRecyclerView.adapter = null
        }
        _binding = null
    }

    fun isSelectionModeActive(): Boolean {
        return if (::musicListManager.isInitialized) {
            musicListManager.getAdapter().isSelectionModeEnabled
        } else {
            false
        }
    }

    fun exitSelectionModeFromAdapter() {
        if (::musicListManager.isInitialized && musicListManager.getAdapter().isSelectionModeEnabled) {
            musicListManager.getAdapter().exitSelectionMode()
        }
    }

    fun getSelectedItemsFromAdapter(): List<Music> {
        return if (::musicListManager.isInitialized) {
            musicListManager.getAdapter().getSelectedMusicItems()
        } else {
            emptyList()
        }
    }

    fun selectAllItemsInAdapter() {
        if (::musicListManager.isInitialized) {
            musicListManager.getAdapter().selectAllItems()
        }
    }

    override fun onDeleteClicked(song: Music) {
        // ... (metodun kodu olduğu kimi qalır)
        Log.i(TAG, "onDeleteClicked: '${song.title}' (Tək silmə dialoqu)")
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_song_confirmation_title)
            .setMessage(getString(R.string.delete_song_confirmation_message, song.title))
            .setPositiveButton(R.string.action_delete) { dialog, _ ->
                Log.d(TAG, "Təsdiq dialoqu: '${song.title}' üçün SİL seçildi.")
                viewModel.deleteSong(song)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.action_cancel) { dialog, _ ->
                Log.d(TAG, "Təsdiq dialoqu: '${song.title}' üçün LƏĞV ET seçildi.")
                dialog.dismiss()
            }
            .show()
    }

    override fun onShareClicked(song: Music) {
        // ... (metodun kodu olduğu kimi qalır)
        Log.d(TAG, "onShareClicked: '${song.title}' (Tək paylaşma)")
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, song.contentUri)
                putExtra(Intent.EXTRA_TITLE, song.title)
                putExtra(Intent.EXTRA_SUBJECT, "${song.title} - ${song.artist}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_song_via)))
        } catch (e: Exception) {
            Log.e(TAG, "Mahnı paylaşılarkən xəta: ${e.localizedMessage}", e)
            Toast.makeText(requireContext(), getString(R.string.error_sharing_song), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSetAsRingtoneClicked(song: Music) {
        // ... (metodun kodu olduğu kimi qalır)
        Log.i(TAG, "onSetAsRingtoneClicked: '${song.title}' üçün çağırıldı.")
        pendingRingtoneSong = song
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(requireContext())) {
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:" + requireActivity().packageName)
                }
                try {
                    requestWriteSettingsLauncher.launch(intent)
                    Toast.makeText(requireContext(), getString(R.string.request_write_settings_permission), Toast.LENGTH_LONG).show()
                } catch (e: ActivityNotFoundException) {
                    Log.e(TAG, "ACTION_MANAGE_WRITE_SETTINGS üçün Activity tapılmadı.", e)
                    Toast.makeText(requireContext(), "Ayarlar ekranı açıla bilmədi.", Toast.LENGTH_SHORT).show()
                    pendingRingtoneSong = null
                }
            } else {
                setSongAsRingtone(song)
                pendingRingtoneSong = null
            }
        } else {
            setSongAsRingtone(song)
            pendingRingtoneSong = null
        }
    }

    private fun setSongAsRingtone(song: Music) {
        // ... (metodun kodu olduğu kimi qalır)
        Log.i(TAG, "setSongAsRingtone: '${song.title}'. Path: ${song.path}")
        val context = requireContext()
        val sourceFile = File(song.path)
        if (!sourceFile.exists()) {
            Log.e(TAG, "Fayl tapılmadı: ${song.path}")
            Toast.makeText(context, getString(R.string.ringtone_file_not_found), Toast.LENGTH_SHORT).show()
            return
        }
        val fileName = "${song.title}_${song.artist}_ringtone.mp3".replace(Regex("[^a-zA-Z0-9.-]"), "_")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.TITLE, song.title)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
            put(MediaStore.Audio.Media.ARTIST, song.artist)
            put(MediaStore.Audio.Media.IS_RINGTONE, true)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, false)
            put(MediaStore.Audio.Media.IS_ALARM, false)
            put(MediaStore.Audio.Media.IS_MUSIC, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            } else {
                val ringtoneDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES)
                if (!ringtoneDir.exists()) { ringtoneDir.mkdirs() }
                val newFile = File(ringtoneDir, fileName)
                put(MediaStore.MediaColumns.DATA, newFile.absolutePath)
            }
        }
        val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        var newRingtoneUri: Uri? = null
        lifecycleScope.launch(Dispatchers.IO) {
            var localOutputStream: OutputStream? = null
            var localInputStream: FileInputStream? = null
            try {
                newRingtoneUri = context.contentResolver.insert(collectionUri, values)
                if (newRingtoneUri == null) { throw IOException("MediaStore.insert null URI qaytardı.") }
                localOutputStream = context.contentResolver.openOutputStream(newRingtoneUri!!)
                    ?: throw IOException("openOutputStream null qaytardı yeni URI üçün.")
                localInputStream = FileInputStream(sourceFile)
                localInputStream.copyTo(localOutputStream)
                localOutputStream.flush()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    context.contentResolver.update(newRingtoneUri!!, values, null, null)
                }
                MediaScannerConnection.scanFile(context, arrayOf(newRingtoneUri!!.path ?: sourceFile.absolutePath), null) { path, uri ->
                    Log.i(TAG, "MediaScanner scanned $path -> $uri")
                    lifecycleScope.launch(Dispatchers.Main) {
                        try {
                            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, newRingtoneUri)
                            Toast.makeText(context, "'${song.title}' ${getString(R.string.set_as_ringtone_success)}", Toast.LENGTH_SHORT).show()
                        } catch (ex: Exception) {
                            Log.e(TAG, "RingtoneManager.setActualDefaultRingtoneUri xətası", ex)
                            Toast.makeText(context, getString(R.string.set_as_ringtone_failed) + " (RingtoneManager)", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Zəng səsi təyin edilərkən xəta baş verdi", e)
                newRingtoneUri?.let { try { context.contentResolver.delete(it, null, null) } catch (delEx: Exception) { Log.e(TAG, "deleteEx", delEx)} }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, getString(R.string.set_as_ringtone_failed) + ": " + e.message, Toast.LENGTH_LONG).show()
                }
            } finally {
                try { localInputStream?.close(); localOutputStream?.close() }
                catch (e: IOException) { Log.e(TAG, "Error closing streams", e) }
            }
        }
    }

    override fun onToggleFavoriteClicked(song: Music, newFavoriteState: Boolean) {
        Log.d(TAG, "Toggle Favorite: '${song.title}', new state: $newFavoriteState")
        viewModel.toggleFavoriteStatus(song.id, newFavoriteState)
    }
}