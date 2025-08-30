package com.ruhidjavadoff.sadmusiqialar.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import android.view.View
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import java.io.File
// CustomBlurTransformation və ya jp.wasabeef importları artıq lazım deyil

object BackgroundSetter {

    private const val TAG = "BackgroundSetter"

    fun applyBackground(context: Context, rootView: View) {
        Log.i(TAG, "--- applyBackground CALLED (StackBlur with Prefs) ---")
        var backgroundPathFromPrefs = PrefsHelper.getString(context, PrefsHelper.KEY_SELECTED_BACKGROUND_PATH)
        val blurRadiusFromPrefs = PrefsHelper.getBackgroundBlurRadius(context)

        Log.d(TAG, "Path from Prefs: '$backgroundPathFromPrefs', BlurRadius from Prefs: $blurRadiusFromPrefs")

        // İstifadə olunacaq son arxa fon yolu
        val effectiveBackgroundPath: String?

        if (backgroundPathFromPrefs.isNullOrBlank()) {
            Log.i(TAG, "No background path in Prefs. Using app default: backgrounds/theme00.webp")
            effectiveBackgroundPath = "backgrounds/theme00.webp"
            // Vacib Qeyd: Bu standart dəyəri PrefsHelper-ə geri yazmırıq.
            // İstifadəçi özü bir seçim edənə qədər bu standart istifadə olunur.
        } else {
            effectiveBackgroundPath = backgroundPathFromPrefs
        }

        // Əgər effektiv yol hələ də boşdursa (məsələn, theme00.webp də tapılmasa və ya başqa bir problem olsa),
        // o zaman arxa fonu təmizlə.
        if (effectiveBackgroundPath.isNullOrBlank()) {
            Log.w(TAG, "Effective background path is blank even after checking default. Clearing background.")
            rootView.background = null
            return
        }

        val loadUri: Any = if (effectiveBackgroundPath.startsWith("backgrounds/")) {
            Uri.parse("file:///android_asset/$effectiveBackgroundPath")
        } else {
            val imageFile = File(effectiveBackgroundPath)
            if (!imageFile.exists()) {
                Log.w(TAG, "applyBackground: Image file not found at path: $effectiveBackgroundPath")
                // Fayl tapılmadıqda standart fona qayıtmaq və ya təmizləmək olar.
                // Təmizləmək daha sadədir, amma istəsəniz burada yenidən theme00.webp-yə cəhd edə bilərsiniz.
                rootView.background = null // Və ya defolt şəkli yenidən yükləməyə cəhd et
                return
            }
            Uri.fromFile(imageFile)
        }
        Log.d(TAG, "Trying to load image from: '$loadUri' for path: '$effectiveBackgroundPath'")

        rootView.post {
            val width = rootView.width
            val height = rootView.height

            if (width <= 0 || height <= 0) {
                Log.w(TAG, "Root view dimensions are zero or invalid ($width x $height). Cannot apply background.")
                return@post
            }
            Log.d(TAG, "applyBackground (in post): Target dimensions: $width x $height")

            Glide.with(context.applicationContext)
                .asBitmap()
                .load(loadUri)
                .override(width, height)
                .centerCrop()
                .into(object : CustomTarget<Bitmap>() {
                    override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                        Log.i(TAG, "onResourceReady: Bitmap loaded for '$effectiveBackgroundPath'. Dimensions: ${resource.width}x${resource.height}. Intended blur radius: $blurRadiusFromPrefs")
                        if (blurRadiusFromPrefs > 0) {
                            Log.d(TAG, "Applying StackBlur with radius: $blurRadiusFromPrefs")
                            val blurredBitmap = applyStackBlur(resource, blurRadiusFromPrefs) // applyStackBlur sizin metodunuzdur
                            if (blurredBitmap != null) {
                                rootView.background = BitmapDrawable(context.resources, blurredBitmap)
                                Log.i(TAG, "StackBlurred background applied successfully.")
                            } else {
                                Log.w(TAG, "StackBlur returned null, applying original bitmap.")
                                rootView.background = BitmapDrawable(context.resources, resource)
                            }
                        } else {
                            Log.d(TAG, "Blur radius is 0, applying original bitmap.")
                            rootView.background = BitmapDrawable(context.resources, resource)
                        }
                    }

                    override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {
                        rootView.background = placeholder
                        Log.d(TAG, "Glide load cleared.")
                    }

                    override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                        // Şəkil yüklənə bilmədikdə (məsələn, theme00.webp assets-də yoxdursa)
                        // burada başqa bir standart rəng və ya heç bir şey təyin edə bilərsiniz.
                        rootView.background = errorDrawable
                        Log.e(TAG, "Glide failed to load image for background: $effectiveBackgroundPath")
                    }
                })
        }
    }

    // Stack Blur Alqoritmi (Sizin təqdim etdiyiniz)
    private fun applyStackBlur(bitmap: Bitmap, radius: Int): Bitmap? {
        if (radius < 1) return bitmap // Bulur radiusu 1-dən kiçikdirsə, orijinalı qaytar

        val width = bitmap.width
        val height = bitmap.height
        val config = bitmap.config ?: Bitmap.Config.ARGB_8888 // ARGB_8888 daha çox uyğunluq üçün
        val bitmapCopy = bitmap.copy(config, true) // Dəyişdirilə bilən kopya

        if (bitmapCopy == null) {
            Log.e(TAG, "applyStackBlur: Failed to copy bitmap.")
            return bitmap // Kopyalama uğursuz olarsa orijinalı qaytar
        }

        val intArray = IntArray(width * height)
        try {
            bitmapCopy.getPixels(intArray, 0, width, 0, 0, width, height)
        } catch (e: Exception) {
            Log.e(TAG, "applyStackBlur: Error getting pixels from bitmap copy.", e)
            return bitmap // Piksel alma xətası olarsa orijinalı qaytar
        }


        val blurRadius = radius.coerceIn(1..25) // Radiusun məqbul aralıqda olmasını təmin et
        Log.d(TAG, "StackBlur started with radius: $blurRadius for ${width}x$height image")

        // Sizin stackBlur və blur metodlarınızı burada çağırırıq
        // (Bu metodların bu sinif içində private olaraq mövcud olduğunu fərz edirik)
        stackBlurInternal(intArray, width, height, blurRadius) // Metod adını dəyişdim ki, property ilə konflikt olmasın

        try {
            bitmapCopy.setPixels(intArray, 0, width, 0, 0, width, height)
        } catch (e: Exception) {
            Log.e(TAG, "applyStackBlur: Error setting pixels to bitmap copy.", e)
            return bitmap // Piksel təyin etmə xətası olarsa orijinalı qaytar
        }

        Log.d(TAG, "StackBlur finished.")
        return bitmapCopy
    }

    // Sizin stackBlur metodunuz (adını dəyişdim ki, property ilə qarışmasın)
    private fun stackBlurInternal(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val wm = width - 1
        val hm = height - 1
        val wh = width * height
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        var rsum: Int
        var gsum: Int
        var bsum: Int
        var x: Int
        var y: Int
        var i: Int
        var p: Int
        var yp: Int
        var yi: Int
        var yw: Int
        val vmin = IntArray(Math.max(width, height))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        i = 0
        while (i < 256 * divsum) {
            dv[i] = (i / divsum)
            i++
        }

        yi = 0
        yw = yi

        val stack = Array(div) { IntArray(3) }
        var stackpointer: Int
        var stackstart: Int
        var sir: IntArray
        var rbs: Int
        val r1 = radius + 1
        var routsum: Int
        var goutsum: Int
        var boutsum: Int
        var rinsum: Int
        var ginsum: Int
        var binsum: Int

        y = 0
        while (y < height) {
            bsum = 0
            gsum = bsum
            rsum = gsum
            boutsum = rsum
            goutsum = boutsum
            routsum = goutsum
            binsum = routsum
            ginsum = binsum
            rinsum = ginsum
            i = -radius
            while (i <= radius) {
                p = pixels[yi + Math.min(wm, Math.max(i, 0))]
                sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = (p and 0x0000ff)
                rbs = r1 - Math.abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                i++
            }
            stackpointer = radius

            x = 0
            while (x < width) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (y == 0) {
                    vmin[x] = Math.min(x + radius + 1, wm)
                }
                p = pixels[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = (p and 0x0000ff)
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[(stackpointer) % div]
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]
                yi++
                x++
            }
            yw += width
            y++
        }
        x = 0
        while (x < width) {
            bsum = 0
            gsum = bsum
            rsum = gsum
            boutsum = rsum
            goutsum = boutsum
            routsum = goutsum
            binsum = routsum
            ginsum = binsum
            rinsum = ginsum
            yp = -radius * width
            i = -radius
            while (i <= radius) {
                yi = Math.max(0, yp) + x
                sir = stack[i + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                rbs = r1 - Math.abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) {
                    yp += width
                }
                i++
            }
            yi = x
            stackpointer = radius
            y = 0
            while (y < height) {
                pixels[yi] =
                    -0x1000000 or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                stackstart = stackpointer - radius + div
                sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (x == 0) {
                    vmin[y] = Math.min(y + r1, hm) * width
                }
                p = x + vmin[y]
                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]
                yi += width
                y++
            }
            x++
        }
    }
    // `blur` metodunuz burada artıq lazım deyil, çünki `stackBlurInternal` özü bu məntiqi ehtiva edir.
    // Əgər əvvəlki kodunuzda `blur` metodu ayrı idisə və `stackBlur` onu çağırırdısa,
    // o zaman həmin strukturu saxlaya bilərsiniz. Mən sizin verdiyiniz son `BackgroundSetter`-i
    // əsas götürərək birləşdirdim. Sizin `stackBlur` implementasiyanız daha detallı və doğrudur.
}

