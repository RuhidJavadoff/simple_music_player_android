package com.ruhidjavadoff.sadmusiqialar // Sizin paket adınızla əvəz edin

import android.content.Context
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.annotation.GlideModule
import com.bumptech.glide.module.AppGlideModule
import com.bumptech.glide.request.RequestOptions
import android.util.Log

@GlideModule
class MyAppGlideModule : AppGlideModule() {
    override fun applyOptions(context: Context, builder: GlideBuilder) {
        // Burada Glide üçün xüsusi seçimlər təyin edə bilərsiniz.
        // Məsələn, loglama səviyyəsini artıra bilərsiniz:
        builder.setLogLevel(Log.VERBOSE) // Glide-ın daha çox log verməsi üçün

        // Standart sorğu seçimləri təyin edə bilərsiniz, məsələn, disk keşləmə strategiyası
        // builder.setDefaultRequestOptions(
        //     RequestOptions()
        //         .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
        // )
        Log.i("MyAppGlideModule", "Custom AppGlideModule applyOptions called.")
    }

    // Bu metodu override etmək vacibdir, hətta içində heç nə etməsəniz belə,
    // bəzi köhnə versiyalarda problemlərin qarşısını alır.
    override fun isManifestParsingEnabled(): Boolean {
        return false
    }
}
    