package com.ruhidjavadoff.sadmusiqialar.utils // Sizin paket adınızla əvəz edin

import android.content.Context
import android.graphics.Bitmap
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicBlur
import android.util.Log // YENİ: Log üçün import əlavə edildi
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.security.MessageDigest

class CustomBlurTransformation(
    private val context: Context,
    private val radius: Int // Bulurluq radiusu (1-25 aralığında tövsiyə olunur)
) : BitmapTransformation() {

    // Glide-ın bu transformasiyanı keşləməsi üçün unikal bir ID
    // Radius dəyişdikdə ID də dəyişməlidir ki, fərqli bulurluqlar üçün fərqli keşlər yaransın.
    private val id: String = "com.ruhidjavadoff.sadmusiqialar.utils.CustomBlurTransformation.$radius"
    private val idBytes: ByteArray = id.toByteArray(Charsets.UTF_8)

    override fun transform(
        pool: BitmapPool,
        toTransform: Bitmap,
        outWidth: Int,
        outHeight: Int
    ): Bitmap {
        // Giriş bitmap-inin ölçülərini qoruyaq
        val width = toTransform.width
        val height = toTransform.height

        // Çıxış üçün yeni bir bitmap yaradırıq (və ya pool-dan alırıq)
        val blurredBitmap = pool.get(width, height, Bitmap.Config.ARGB_8888)

        // RenderScript konteksti yaradırıq
        var rs: RenderScript? = null
        try {
            rs = RenderScript.create(context.applicationContext) // Application context istifadə etmək daha təhlükəsizdir
            rs.messageHandler = RenderScript.RSMessageHandler() // Xəta mesajları üçün

            // Giriş və çıxış üçün RenderScript Allocation-ları yaradırıq
            val input = Allocation.createFromBitmap(rs, toTransform, Allocation.MipmapControl.MIPMAP_NONE, Allocation.USAGE_SCRIPT)
            val output = Allocation.createTyped(rs, input.type)

            // ScriptIntrinsicBlur (bulurlaşdırma skripti) yaradırıq
            val script = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs))
            script.setInput(input)




            // Bulurluq radiusunu təyin edirik (1.0f - 25.0f aralığında olmalıdır)
            val blurRadiusFloat = radius.coerceIn(1, 25).toFloat()
            script.setRadius(blurRadiusFloat)

            // Skripti icra edirik (bulurlaşdırma)
            script.forEach(output)

            // Nəticəni çıxış bitmap-inə kopyalayırıq
            output.copyTo(blurredBitmap)

            // İstifadə olunmuş RenderScript obyektlərini məhv edirik
            input.destroy()
            output.destroy()
            script.destroy()
        } catch (e: Exception) {
            Log.e("CustomBlurTransform", "Error during RenderScript blur", e)
            pool.put(blurredBitmap) // Əgər xəta baş verdisə, pool-a qaytar
            return toTransform // Orijinalı qaytar
        } finally {
            rs?.destroy() // RenderScript kontekstini məhv edirik
        }

        return blurredBitmap
    }

    override fun updateDiskCacheKey(messageDigest: MessageDigest) {
        messageDigest.update(idBytes)
    }

    override fun equals(other: Any?): Boolean {
        return other is CustomBlurTransformation && other.radius == radius
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}
