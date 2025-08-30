package com.ruhidjavadoff.sadmusiqialar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
// import android.content.res.Configuration // Artıq birbaşa istifadə olunmur
import android.graphics.*
import android.net.Uri
import android.os.Build
// import android.provider.MediaStore // Birbaşa istifadə olunmur
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat // Hələ də getColor üçün istifadə oluna bilər, amma RemoteViews özü həll edəcək
import androidx.core.graphics.drawable.toBitmap
import com.ruhidjavadoff.sadmusiqialar.MainActivity
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.service.MusicService
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper
import java.io.FileNotFoundException

class MusicAppWidget : AppWidgetProvider() {

    private val TAG = "MusicAppWidgetLogs"

    companion object {
        const val ACTION_PLAY_PAUSE_WIDGET = "com.ruhidjavadoff.sadmusiqialar.ACTION_PLAY_PAUSE_WIDGET"
        const val ACTION_NEXT_WIDGET = "com.ruhidjavadoff.sadmusiqialar.ACTION_NEXT_WIDGET"
        const val ACTION_PREVIOUS_WIDGET = "com.ruhidjavadoff.sadmusiqialar.ACTION_PREVIOUS_WIDGET"
        const val ACTION_UPDATE_WIDGET_UI = "com.ruhidjavadoff.sadmusiqialar.ACTION_UPDATE_WIDGET_UI"

        fun sendUpdateBroadcast(context: Context) {
            val intent = Intent(context, MusicAppWidget::class.java).apply {
                action = ACTION_UPDATE_WIDGET_UI
            }
            context.sendBroadcast(intent)
            Log.d("MusicAppWidgetLogs", "ACTION_UPDATE_WIDGET_UI broadcast-i göndərildi.")
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        Log.d(TAG, "onUpdate çağırıldı. Widget ID-ləri: ${appWidgetIds.joinToString()}")
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action
        Log.d(TAG, "onReceive çağırıldı. Action: $action")

        if (ACTION_UPDATE_WIDGET_UI == action) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisAppWidget = ComponentName(context.packageName, javaClass.name)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget)
            Log.d(TAG, "ACTION_UPDATE_WIDGET_UI alındı. Bütün widget-lər yenilənir (${appWidgetIds.size} ədəd).")
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    private fun updateAppWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        Log.d(TAG, "updateAppWidget çağırıldı: widgetId $appWidgetId")
        val views = RemoteViews(context.packageName, R.layout.music_widget_layout)

        val trackTitle = PrefsHelper.getWidgetTrackTitle(context)
        val artistName = PrefsHelper.getWidgetArtistName(context)
        val albumArtUriString = PrefsHelper.getWidgetAlbumArtUri(context)
        val isPlaying = PrefsHelper.getWidgetIsPlaying(context)

        Log.d(TAG, "Widget $appWidgetId üçün məlumatlar: Başlıq='$trackTitle', İfaçı='$artistName', ArtUri='$albumArtUriString', Çalır=$isPlaying")

        // Mətnləri və rənglərini təyin et (sistem avtomatik düzgün rəngi seçəcək)
        views.setTextViewText(R.id.widget_track_title, trackTitle ?: context.getString(R.string.widget_default_title))
        views.setTextColor(R.id.widget_track_title, ContextCompat.getColor(context, R.color.widget_text_primary))

        views.setTextViewText(R.id.widget_artist_name, artistName ?: context.getString(R.string.widget_default_artist))
        views.setTextColor(R.id.widget_artist_name, ContextCompat.getColor(context, R.color.widget_text_secondary))


        val cornerRadiusPx = context.resources.getDimensionPixelSize(R.dimen.widget_album_art_corner_radius).toFloat()
        val imageSizePx = context.resources.getDimensionPixelSize(R.dimen.widget_album_art_size)
        var albumArtBitmap: Bitmap? = null
        if (albumArtUriString != null) {
            albumArtBitmap = getRoundedBitmapFromContentUri(context, albumArtUriString, cornerRadiusPx, imageSizePx, imageSizePx)
        }

        if (albumArtBitmap != null) {
            views.setImageViewBitmap(R.id.widget_album_art, albumArtBitmap)
        } else {
            try {
                val defaultRoundedBitmap = getRoundedBitmapFromDrawable(
                    context,
                    R.drawable.ic_playeralbom, // Sizin standart şəkil drawable-ınız
                    cornerRadiusPx,
                    imageSizePx,
                    imageSizePx
                )
                if (defaultRoundedBitmap != null) {
                    views.setImageViewBitmap(R.id.widget_album_art, defaultRoundedBitmap)
                } else {
                    views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_playeralbom)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Widget $appWidgetId üçün standart albom şəkli emal edilərkən xəta", e)
                views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_playeralbom)
            }
        }

        // Play/Pause düyməsinin ikonunu dəyişirik
        if (isPlaying) {
            views.setImageViewResource(R.id.widget_btn_play_pause, R.drawable.ic_pause) // Sizin pauza ikonunuz
        } else {
            views.setImageViewResource(R.id.widget_btn_play_pause, R.drawable.ic_play) // Sizin play ikonunuz
        }

        // Düymə ikonlarının rəngini setColorFilter ilə təyin et
        // Sistem avtomatik olaraq values və ya values-night-dan düzgün @color/widget_icon_tint-i seçəcək
        val iconTintColor = ContextCompat.getColor(context, R.color.widget_icon_tint)
        views.setInt(R.id.widget_btn_previous, "setColorFilter", iconTintColor)
        views.setInt(R.id.widget_btn_play_pause, "setColorFilter", iconTintColor)
        views.setInt(R.id.widget_btn_next, "setColorFilter", iconTintColor)
        Log.d(TAG, "Widget $appWidgetId: İkon rəngi təyin edildi: #${Integer.toHexString(iconTintColor)}")


        val openAppIntent = Intent(context, MainActivity::class.java)
        openAppIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val openAppPendingIntent = PendingIntent.getActivity(context, appWidgetId, openAppIntent, pendingIntentFlags)
        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)

        val playPauseServiceIntent = Intent(context, MusicService::class.java).apply { action = MusicAppWidget.ACTION_PLAY_PAUSE_WIDGET }
        val playPausePendingIntent = PendingIntent.getService(context, appWidgetId + 100, playPauseServiceIntent, pendingIntentFlags)
        views.setOnClickPendingIntent(R.id.widget_btn_play_pause, playPausePendingIntent)

        val nextServiceIntent = Intent(context, MusicService::class.java).apply { action = MusicAppWidget.ACTION_NEXT_WIDGET }
        val nextPendingIntent = PendingIntent.getService(context, appWidgetId + 200, nextServiceIntent, pendingIntentFlags)
        views.setOnClickPendingIntent(R.id.widget_btn_next, nextPendingIntent)

        val previousServiceIntent = Intent(context, MusicService::class.java).apply { action = MusicAppWidget.ACTION_PREVIOUS_WIDGET }
        val previousPendingIntent = PendingIntent.getService(context, appWidgetId + 300, previousServiceIntent, pendingIntentFlags)
        views.setOnClickPendingIntent(R.id.widget_btn_previous, previousPendingIntent)

        try {
            appWidgetManager.updateAppWidget(appWidgetId, views)
            Log.d(TAG, "Widget $appWidgetId müvəffəqiyyətlə yeniləndi (sadələşdirilmiş rəng idarəsi ilə).")
        } catch (e: Exception) {
            Log.e(TAG, "Widget $appWidgetId yenilənərkən xəta: ${e.message}", e)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Log.d(TAG, "onEnabled: İlk widget instansiyası yaradıldı.")
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Log.d(TAG, "onDisabled: Son widget instansiyası silindi.")
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        Log.d(TAG, "onDeleted: Widget(s) silindi: ${appWidgetIds.joinToString()}")
    }
}

// Bitmap-i yuvarlaqlaşdıran köməkçi funksiyalar (dəyişiklik yoxdur)
private fun Bitmap.toRoundedCorners(context: Context, cornerRadiusInPx: Float): Bitmap {
    val output = Bitmap.createBitmap(this.width, this.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val rect = Rect(0, 0, this.width, this.height)
    val rectF = RectF(rect)
    canvas.drawARGB(0, 0, 0, 0)
    canvas.drawRoundRect(rectF, cornerRadiusInPx, cornerRadiusInPx, paint)
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(this, rect, rect, paint)
    return output
}

private fun getRoundedBitmapFromDrawable(context: Context, drawableId: Int, cornerRadiusInPx: Float, width: Int, height: Int): Bitmap? {
    return try {
        ContextCompat.getDrawable(context, drawableId)?.let { drawable ->
            val bitmap = drawable.toBitmap(
                width = if (width > 0) width else drawable.intrinsicWidth,
                height = if (height > 0) height else drawable.intrinsicHeight,
                config = Bitmap.Config.ARGB_8888
            )
            bitmap.toRoundedCorners(context, cornerRadiusInPx)
        }
    } catch (e: Exception) {
        Log.e("BitmapUtils", "Error creating rounded bitmap from drawable ID: $drawableId", e)
        null
    }
}

private fun getRoundedBitmapFromContentUri(context: Context, uriString: String, cornerRadiusInPx: Float, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val contentUri = Uri.parse(uriString)
        context.contentResolver.openInputStream(contentUri)?.use { inputStream ->
            val originalBitmap = BitmapFactory.decodeStream(inputStream)
            if (originalBitmap == null) {
                Log.w("BitmapUtils", "Failed to decode bitmap from URI: $uriString")
                return null
            }
            val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, reqWidth, reqHeight, true)
            if (scaledBitmap != originalBitmap) {
                originalBitmap.recycle()
            }
            scaledBitmap.toRoundedCorners(context, cornerRadiusInPx)
        }
    } catch (e: FileNotFoundException) {
        Log.e("BitmapUtils", "File not found for URI: $uriString", e)
        null
    } catch (e: SecurityException) {
        Log.e("BitmapUtils", "Security exception, permission denied for URI: $uriString", e)
        null
    } catch (e: Exception) {
        Log.e("BitmapUtils", "Error creating rounded bitmap from content URI: $uriString", e)
        null
    }
}
