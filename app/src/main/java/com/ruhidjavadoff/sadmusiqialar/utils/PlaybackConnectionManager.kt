package com.ruhidjavadoff.sadmusiqialar.utils

import android.content.ComponentName
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.ruhidjavadoff.sadmusiqialar.service.MusicService
import java.util.concurrent.ExecutionException

class PlaybackConnectionManager(private val context: Context) {

    private val TAG = "PlaybackConnectionMgr"
    private var mediaController: MediaController? = null
    private lateinit var controllerFuture: ListenableFuture<MediaController>

    // Xaricdən MediaController-ə oxumaq üçün imkan (nullable)
    fun getMediaController(): MediaController? {
        return mediaController
    }

    // Qoşulmağa başlayan funksiya
    fun connect() {
        Log.d(TAG, "connect çağırıldı - MediaController qurulur...")
        // Qoşulma artıq varsa və ya davam edirsə, təkrar etmə
        if (::controllerFuture.isInitialized && !controllerFuture.isDone) {
            Log.d(TAG, "MediaController artıq qurulur.")
            return
        }
        if (mediaController != null) {
            Log.d(TAG, "MediaController artıq qurulub.")
            return
        }

        val sessionToken = SessionToken(
            context, // Activity context yerinə ümumi context
            ComponentName(context, MusicService::class.java)
        )

        Log.d(TAG, "SessionToken yaradıldı: ${sessionToken.toString()}")

        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture.addListener({
            try {
                mediaController = controllerFuture.get()
                // Listener əlavə etməyi və digər əməliyyatları MainActivity-də edəcəyik hələlik
                Log.i(TAG, "MediaController uğurla əldə edildi: $mediaController")
                // Qoşulma uğurlu olduqda xəbər verə bilərik (məs. callback ilə)
                // connectionCallback?.onConnected(mediaController) // Nümunə
            } catch (e: Exception) {
                if (e is InterruptedException || e is ExecutionException) {
                    Log.e(TAG, "MediaController əldə edilərkən xəta baş verdi", e)
                    // Xətanı Activity-ə bildirmək olar
                    // connectionCallback?.onConnectionFailed() // Nümunə
                } else {
                    Log.e(TAG, "MediaController listener-da gözlənilməz xəta", e)
                    // throw e // Və ya xətanı ötürmək
                }
            }
        }, ContextCompat.getMainExecutor(context)) // Main thread-də işlət
    }

    // Qoşulmanı kəsən və resursları azad edən funksiya
    fun disconnect() {
        Log.d(TAG, "disconnect çağırıldı - MediaController azad edilir...")
        if (::controllerFuture.isInitialized) {
            MediaController.releaseFuture(controllerFuture)
        }
        // Listener silməyi də MainActivity-də edəcəyik hələlik
        // mediaController?.removeListener(...)
        mediaController = null
        Log.d(TAG, "MediaController azad edildi.")
    }

    // Qoşulma nəticələrini Activity-ə bildirmək üçün interface (opsional)
    interface ConnectionCallback {
        fun onConnected(controller: MediaController?)
        fun onConnectionFailed()
    }
    // private var connectionCallback: ConnectionCallback? = null
    // fun setConnectionCallback(callback: ConnectionCallback) { this.connectionCallback = callback }

}