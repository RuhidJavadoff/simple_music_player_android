package com.ruhidjavadoff.sadmusiqialar.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.ruhidjavadoff.sadmusiqialar.R // string resursu üçün

// İcazələrlə işləmək üçün köməkçi obyekt (singleton)
object PermissionUtils {

    private const val TAG = "PermissionUtils"

    // Tələb olunan audio icazəsini versiyaya görə təyin et
    val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    // Verilmiş icazənin olub olmadığını yoxla
    fun isAudioPermissionGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            audioPermission
        ) == PackageManager.PERMISSION_GRANTED
    }

    // İcazəni yoxla və lazım gələrsə soruş
    fun checkAndRequestAudioPermission(
        activity: AppCompatActivity, // Activity referansı (shouldShowRequestPermissionRationale üçün)
        launcher: ActivityResultLauncher<String>, // Activity-də qeydiyyatdan keçmiş launcher
        onAlreadyGranted: () -> Unit // İcazə artıq varsa çağırılacaq funksiya
    ) {
        when {
            isAudioPermissionGranted(activity) -> {
                // İcazə artıq var
                onAlreadyGranted()
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    activity.shouldShowRequestPermissionRationale(audioPermission) -> {
                // İstifadəçiyə izahat göstərmək lazımdır (əvvəl imtina edib)
                // ---> DÜZƏLİŞ BURADA: .show() əlavə edildi <---
                Toast.makeText(activity, R.string.permission_rationale, Toast.LENGTH_LONG).show()
                // İcazəni yenidən soruş
                launcher.launch(audioPermission)
            }
            else -> {
                // Birbaşa icazə soruş
                launcher.launch(audioPermission)
            }
        }
    }
}