package com.ruhidjavadoff.sadmusiqialar.data.network // Paket adını yoxlayın

import com.ruhidjavadoff.sadmusiqialar.data.model.OpenverseAudioSearchResponse // Yaratdığınız data modeli
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Openverse API ilə əlaqə qurmaq üçün Retrofit servis interfeysi.
 */
interface OpenverseApiService {

    /**
     * Openverse API-sindən audio məzmun (podcast, musiqi və s.) axtarır.
     */
    @GET("audio/") // Openverse API audio endpoint-i (v1/audio/)
    suspend fun searchAudio(
        @Query("q") query: String,
        @Query("page_size") pageSize: Int = 20,
        @Query("page") page: Int = 1,
        // DÜZƏLİŞ: @Query("license_type") -> @Query("license") olaraq dəyişdirildi
        @Query("license") licenses: String? = null, // Spesifik lisenziyalar üçün (məs: "cc0,by,by-sa")
        @Query("license_type") licenseType: String? = null, // Ümumi lisenziya növləri üçün (məs: "commercial")
        @Query("extension") extension: String? = null,
        @Query("source") source: String? = null,
        @Query("category") category: String? = "podcast",
        @Query("duration") duration: String? = null
    ): Response<OpenverseAudioSearchResponse>
}
