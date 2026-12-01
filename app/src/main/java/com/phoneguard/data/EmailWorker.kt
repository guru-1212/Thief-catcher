package com.phoneguard.data

import android.content.Context
import android.os.BatteryManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.util.concurrent.TimeUnit

/** Sends the intrusion email. Waits for internet and retries, so it still arrives if the phone was offline. */
class EmailWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1L)
        val dao = GuardDatabase.get(applicationContext).intrusions()
        val item = dao.get(id) ?: return Result.success()
        val prefs = Prefs(applicationContext)
        if (!prefs.emailReady()) {
            dao.update(item.copy(emailStatus = EMAIL_OFF, emailError = "Email is not set up"))
            return Result.success()
        }
        val battery = runCatching {
            (applicationContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()
        val (subject, body) = Mailer.intrusionText(item, battery)
        return try {
            Mailer.send(
                gmail = prefs.gmailAddress,
                appPassword = prefs.appPassword,
                to = prefs.recipient(),
                subject = subject,
                body = body,
                attachment = item.photoPath?.let { File(it) },
            )
            dao.update(item.copy(emailStatus = EMAIL_SENT, emailError = null))
            Result.success()
        } catch (e: WrongLoginException) {
            dao.update(item.copy(emailStatus = EMAIL_FAILED, emailError = e.message))
            Result.failure()
        } catch (e: Exception) {
            if (runAttemptCount < MAX_TRIES) {
                dao.update(item.copy(emailStatus = EMAIL_PENDING, emailError = "Retrying: ${e.message ?: e.javaClass.simpleName}"))
                Result.retry()
            } else {
                dao.update(item.copy(emailStatus = EMAIL_FAILED, emailError = e.message ?: e.javaClass.simpleName))
                Result.failure()
            }
        }
    }

    companion object {
        private const val KEY_ID = "id"
        private const val MAX_TRIES = 8

        fun enqueue(context: Context, intrusionId: Long) {
            val request = OneTimeWorkRequestBuilder<EmailWorker>()
                .setInputData(workDataOf(KEY_ID to intrusionId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("email-$intrusionId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
