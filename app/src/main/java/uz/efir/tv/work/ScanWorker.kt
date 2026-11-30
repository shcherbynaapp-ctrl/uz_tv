package uz.efir.tv.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import uz.efir.tv.EfirApp
import java.util.concurrent.TimeUnit

/** Фонова перевірка каналів: при запуску додатка список уже актуальний. */
class ScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = EfirApp.repo
        // Якщо перевірка була зовсім нещодавно (наприклад, додаток відкрито), пропускаємо.
        if (repo.lastScanAge() < 60 * 60 * 1000L) return Result.success()
        repo.ensureLoadedFromCache()
        repo.scanNow()
        return Result.success()
    }

    companion object {
        private const val NAME = "efir-scan"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ScanWorker>(4, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                // Перший запуск не одразу: при відкритті додаток і так перевіряє канали.
                .setInitialDelay(4, TimeUnit.HOURS)
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
