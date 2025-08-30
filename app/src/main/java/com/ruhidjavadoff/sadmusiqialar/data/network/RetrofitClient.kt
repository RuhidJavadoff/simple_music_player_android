package com.ruhidjavadoff.sadmusiqialar.data.network

import android.app.Application // Application importu
import android.content.Context
import android.content.pm.ApplicationInfo // ApplicationInfo importu
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private const val BASE_URL = "https://api.openverse.org/v1/"
    private var applicationContext: Context? = null

    // RetrofitClient-i başlamaq üçün Application kontekstini qəbul edən metod
    fun init(application: Application) {
        applicationContext = application.applicationContext
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (isAppDebuggable()) {
            HttpLoggingInterceptor.Level.BODY
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
    }

    // Tətbiqin debuggable olub-olmadığını yoxlayan köməkçi funksiya
    private fun isAppDebuggable(): Boolean {
        return applicationContext?.let {
            (it.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        } ?: false // Əgər kontekst null-dırsa, debuggable deyil kimi qəbul et (təhlükəsizlik üçün)
    }

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val instance: OpenverseApiService by lazy {
        if (applicationContext == null) {
            throw IllegalStateException("RetrofitClient must be initialized by calling init() in your Application class.")
        }
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenverseApiService::class.java)
    }
}
