package com.scholarbrain.app.tools

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.scholarbrain.app.ScholarBrainApp
import java.util.concurrent.TimeUnit

class BriefingWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ScholarBrainApp ?: return Result.failure()
        val settings = app.container.settingsRepository.getCurrentSettings()
        val res = app.container.briefingGenerator.generateAndNotify(settings)
        return if (res.isSuccess) Result.success() else Result.retry()
    }
}

object BriefingScheduler {
    private const val UNIQUE_WORK_NAME = "scholar_brain_daily_briefing"

    fun setDailyScheduleEnabled(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (enabled) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<BriefingWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } else {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
