package com.ruhidjavadoff.sadmusiqialar.repository

import android.util.Log
import com.ruhidjavadoff.sadmusiqialar.data.model.OpenverseAudioSearchResponse
import com.ruhidjavadoff.sadmusiqialar.data.network.OpenverseApiService
import com.ruhidjavadoff.sadmusiqialar.data.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OpenverseRepository {
    private val apiService: OpenverseApiService = RetrofitClient.instance
    private val TAG = "OpenverseRepository"

    suspend fun searchPodcasts(
        query: String,
        licenses: String? = "cc0,pdm,by,by-sa,by-nc,by-nd,by-nc-sa,by-nc-nd",
        licenseTypeForAPI: String? = null,
        category: String? = "podcast",
        source: String? = null, // DÜZƏLİŞ: source parametri imzaya əlavə edildi
        page: Int = 1,
        pageSize: Int = 20
    ): ResultWrapper<OpenverseAudioSearchResponse> {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Axtarış sorğusu göndərilir: query='$query', category='$category', licenses='$licenses', licenseTypeForAPI='$licenseTypeForAPI', source='$source', page=$page, pageSize=$pageSize")
                val response = apiService.searchAudio(
                    query = query,
                    licenses = licenses,
                    licenseType = licenseTypeForAPI,
                    category = category,
                    source = source, // DÜZƏLİŞ: source parametri API çağırışına ötürülür
                    page = page,
                    pageSize = pageSize
                )
                if (response.isSuccessful) {
                    response.body()?.let {
                        Log.d(TAG, "Uğurlu cavab alındı: ${it.results.size} nəticə tapıldı (Səhifə: ${it.page}/${it.pageCount}, Ümumi: ${it.resultCount}).")
                        ResultWrapper.Success(it)
                    } ?: run {
                        Log.e(TAG, "API cavabı uğurlu, amma body (məzmun) boşdur.")
                        ResultWrapper.Error("API cavabı uğurlu, amma məzmun boşdur.", response.code())
                    }
                } else {
                    val errorBody = response.errorBody()?.string() ?: "Bilinməyən xəta məzmunu"
                    Log.e(TAG, "API xətası: Kod ${response.code()} - ${response.message()}. Xəta məzmunu: $errorBody")
                    ResultWrapper.Error("API xətası: ${response.code()} - ${response.message()}", response.code())
                }
            } catch (e: Exception) {
                Log.e(TAG, "Şəbəkə sorğusu zamanı xəta baş verdi: ${e.message}", e)
                ResultWrapper.Error("Şəbəkə xətası və ya başqa bir problem: ${e.localizedMessage ?: "Bilinməyən xəta"}", null)
            }
        }
    }
}

sealed class ResultWrapper<out T> {
    data class Success<out T>(val value: T) : ResultWrapper<T>()
    data class Error(val message: String?, val errorCode: Int? = null) : ResultWrapper<Nothing>()
    object Loading : ResultWrapper<Nothing>()
}