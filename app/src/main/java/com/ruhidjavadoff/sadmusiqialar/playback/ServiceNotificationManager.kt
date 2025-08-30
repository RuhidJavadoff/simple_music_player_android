package com.ruhidjavadoff.sadmusiqialar.utils // Və ya .notification paketi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.ruhidjavadoff.sadmusiqialar.R // R importu

/**
 * MusicService üçün bildirişləri idarə edən sinif.
 */
class ServiceNotificationManager(private val context: Context) {

    private val TAG = "ServiceNotificationMgr"

    companion object {
        // Bildiriş üçün sabit ID və Kanal ID-si
        // Bunlar MusicService-dəki ilə eyni olmalıdır
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "music_playback_channel"
    }

    /**
     * Android O (API 26) və yuxarısı üçün bildiriş kanalını yaradır.
     * Bu metod Service-in onCreate metodunda çağırılmalıdır.
     */
    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = context.getString(R.string.channel_name) // strings.xml-dən
            val descriptionText = context.getString(R.string.channel_description) // strings.xml-dən
            val importance = NotificationManager.IMPORTANCE_LOW // Aşağı prioritet
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false) // Nişan göstərmə
            }
            // Kanalı sistemə qeyd et
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "Bildiriş kanalı yaradıldı.")
        }
    }

    /**
     * Sadə bir playback bildirişi yaradır.
     * TODO: Bu bildirişi PlayerNotificationManager və ya manual olaraq
     * media məlumatları və idarəetmə düymələri ilə təkmilləşdirmək lazımdır.
     * @return Yaradılmış Notification obyekti.
     */
    fun createNotification(): Notification {
        // Hazırda çox sadə bir bildiriş qaytarır
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_default_music_icon) // Bu ikon olmalıdır
            .setContentTitle(context.getString(R.string.notification_title)) // strings.xml-dən
            .setContentText(context.getString(R.string.notification_text)) // strings.xml-dən
            .setPriority(NotificationCompat.PRIORITY_LOW)
        // .setOngoing(true) // Foreground service üçün lazım ola bilər
        // .setContentIntent(getMainActivityPendingIntent()) // Activity-ə qayıtmaq üçün
        return builder.build()
    }

    // TODO: MainActivity-ə qayıtmaq üçün PendingIntent yaradan funksiya
    // private fun getMainActivityPendingIntent(): PendingIntent { ... }

    // TODO: PlayerNotificationManager istifadə edəcəksək, onunla bağlı metodlar
    // fun showNotificationForPlayer(player: Player, sessionToken: MediaSession.Token?) { ... }
    // fun hideNotification() { ... }
    // fun release() { ... }

}
