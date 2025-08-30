package com.ruhidjavadoff.sadmusiqialar // Paket adınızı yoxlayın

import android.app.Application
import com.ruhidjavadoff.sadmusiqialar.data.network.RetrofitClient // RetrofitClient-i import edin

class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // RetrofitClient-i tətbiq başladığında başlat
        RetrofitClient.init(this)
    }
}
