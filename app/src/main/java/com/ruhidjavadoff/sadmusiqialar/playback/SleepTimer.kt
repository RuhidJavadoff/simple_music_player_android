package com.ruhidjavadoff.sadmusiqialar.utils

import android.util.Log
import kotlinx.coroutines.* // Coroutine üçün importlar
import java.util.concurrent.TimeUnit

/**
 * Yuxu taymerini idarə etmək üçün sinif.
 * Coroutine-lərdən istifadə edir.
 *
 * @param scope Taymer coroutine-inin işləyəcəyi CoroutineScope.
 * Adətən Service-in scope-u olur (məsələn, serviceScope).
 */
class SleepTimer(private val scope: CoroutineScope) {

    private val TAG = "SleepTimerUtil"
    private var timerJob: Job? = null // Aktiv taymer coroutine-i üçün Job

    /**
     * Yuxu taymerini başladır. Əgər artıq aktiv taymer varsa, onu ləğv edir.
     *
     * @param durationMinutes Taymerin müddəti (dəqiqə ilə). 0 və ya mənfi dəyər taymeri ləğv edir.
     * @param onTimerFinished Vaxt bitdikdə çağırılacaq lambda funksiyası.
     */
    fun startTimer(durationMinutes: Int, onTimerFinished: () -> Unit) {
        cancelTimer() // Əvvəlki taymeri ləğv et

        if (durationMinutes > 0) {
            val durationMillis = TimeUnit.MINUTES.toMillis(durationMinutes.toLong())
            Log.d(TAG, "Yeni taymer qurulur: $durationMinutes dəqiqə ($durationMillis ms)")

            timerJob = scope.launch { // Verilmiş scope-da coroutine başlat
                try {
                    delay(durationMillis) // Gözlə
                    // Gözləmə bitdikdə (və ləğv edilməyibsə)
                    Log.i(TAG, "Yuxu taymeri bitdi!")
                    onTimerFinished() // Callback-i çağır
                    timerJob = null // Job bitdi
                } catch (e: CancellationException) {
                    Log.d(TAG, "Yuxu taymeri coroutine ləğv edildi.")
                    // Heç nə etmirik, çünki ləğv edilməsi istənilib
                } catch (e: Exception) {
                    Log.e(TAG, "Yuxu taymeri coroutine zamanı xəta", e)
                    // Xəta olarsa, callback-i çağırmırıq
                    timerJob = null
                }
            }
        } else {
            Log.d(TAG, "Taymer sıfırlandı və ya mənfi dəyər verildi (müddət 0).")
        }
    }

    companion object {
        const val EXTRA_TIMER_DURATION_MINUTES = "com.ruhidjavadoff.sadmusiqialar.EXTRA_TIMER_DURATION_MINUTES" // Və ya başqa unikal ad
    }

    /**
     * Aktiv yuxu taymerini ləğv edir.
     */
    fun cancelTimer() {
        timerJob?.let {
            if (it.isActive) {
                it.cancel() // Coroutine-i ləğv et
                Log.d(TAG, "Aktiv yuxu taymeri coroutine ləğv edildi.")
            }
            timerJob = null
        }
    }

    /**
     * Hazırda taymerin aktiv olub olmadığını yoxlayır.
     * @return Taymer aktivdirsə true, əks halda false.
     */
    fun isTimerActive(): Boolean {
        return timerJob?.isActive == true
    }
}
