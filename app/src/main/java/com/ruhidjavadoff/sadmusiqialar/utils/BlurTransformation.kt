package com.ruhidjavadoff.sadmusiqialar.utils // Paket adınızı yoxlayın

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.util.Log
import android.os.Build
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicBlur
import androidx.annotation.RequiresApi
import coil.size.Size
import coil.transform.Transformation

/**
 * Coil üçün şəkillərə blur effekti tətbiq edən Transformation sinfi.
 *
 * @param context Application context.
 * @param radius Blur radiusu (0.0 ilə 25.0 arasında). Dəyər artdıqca blur effekti güclənir.
 * @param sampling Şəklin ölçüsünü kiçiltmək üçün istifadə olunan faktor. Daha böyük dəyər daha sürətli,
 * amma daha az dəqiq blur ilə nəticələnir. 1.0 orijinal ölçüdür.
 */
class BlurTransformation(
    private val context: Context,
    private val radius: Float = 10f, // Defolt blur radiusu
    private val sampling: Float = 1f   // Defolt sampling faktoru
) : Transformation {

    override val cacheKey: String = "${javaClass.name}-$radius-$sampling"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val scaledWidth = (input.width / sampling).toInt()
        val scaledHeight = (input.height / sampling).toInt()

        // Əgər ölçülər çox kiçikdirsə və ya sıfırdırsa, orijinal bitmapı qaytar
        if (scaledWidth <= 0 || scaledHeight <= 0) {
            return input
        }

        val output = Bitmap.createScaledBitmap(input, scaledWidth, scaledHeight, true)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12 (API 31) və daha yuxarı versiyalar üçün RenderScript əvəzinə SoftwareBitmap
            // və ya başqa blur alqoritmləri istifadə edilə bilər.
            // Sadəlik üçün hələlik RenderScript-in köhnə versiyasını istifadə edirik,
            // amma bu, gələcəkdə yenilənməlidir.
            // Alternativ olaraq, aşağıdakı rsBlur funksiyasını istifadə edə bilərsiniz
            // və ya başqa bir blur kitabxanası (məsələn, StackBlur) əlavə edə bilərsiniz.
            // Hələlik, Android 12+ üçün daha sadə bir blur və ya heç bir blur tətbiq etməyəcəyik
            // və ya RenderScript-in köhnə API-sini istifadə etməyə davam edəcəyik (əgər cihaz dəstəkləyirsə).
            // Bu nümunədə RenderScript istifadə olunur.
            try {
                rsBlur(context.applicationContext, output, radius.coerceIn(0.1f, 25f))
            } catch (e: Exception) {
                // RenderScript xətası baş verərsə, orijinal (ölçüsü dəyişdirilmiş) bitmapı qaytar
                output
            }
        } else {
            // Android 12-dən əvvəlki versiyalar üçün RenderScript
            try {
                rsBlur(context.applicationContext, output, radius.coerceIn(0.1f, 25f))
            } catch (e: Exception) {
                output
            }
        }
    }

    // RenderScript istifadə edərək blur tətbiq edən funksiya
    // Bu funksiya Build.VERSION_CODES.S-dən əvvəl daha etibarlıdır.
    // API 31+ üçün RenderScript deprecated olub.
    @Suppress("DEPRECATION")
    private fun rsBlur(context: Context, source: Bitmap, radius: Float): Bitmap {
        var rs: RenderScript? = null
        var input: Allocation? = null
        var output: Allocation? = null
        var script: ScriptIntrinsicBlur? = null
        try {
            rs = RenderScript.create(context)
            rs.messageHandler = RenderScript.RSMessageHandler() // Xətaları tutmaq üçün
            input = Allocation.createFromBitmap(rs, source, Allocation.MipmapControl.MIPMAP_NONE, Allocation.USAGE_SCRIPT)
            output = Allocation.createTyped(rs, input.type)
            script = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs))

            script.setInput(input)
            script.setRadius(radius) // Blur radiusu (0 < r <= 25)
            script.forEach(output)
            output.copyTo(source) // Nəticəni orijinal (ölçüsü dəyişdirilmiş) bitmapa köçür
        } catch (e: Exception) {
            // Xəta baş verərsə, log yaz və orijinal bitmapı qaytar
            Log.e("BlurTransformation", "RenderScript blur xətası: ${e.message}")
            return source // Xəta halında dəyişdirilməmiş source-u qaytar
        } finally {
            // Resursları təmizlə
            rs?.destroy()
            input?.destroy()
            output?.destroy()
            script?.destroy()
        }
        return source
    }
}
