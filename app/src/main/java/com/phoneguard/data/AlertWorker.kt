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

/**
 * Sends one alert by email and/or Telegram. Waits for internet and retries, so it still arrives if the
 * phone was offline. Each channel is tracked separately, so a retry never sends the same message twice.
 */
class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, -1L)
        val dao = GuardDatabase.get(applicationContext).intrusions()
        val item = dao.get(id) ?: return Result.success()
        val prefs = Prefs(applicationContext)
        val battery = runCatching {
            (applicationContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()
        val (subject, body) = Alerts.text(item, battery)
        val canRetry = runAttemptCount < MAX_TRIES
        var current = item
        var retry = false

        if (item.emailStatus == EMAIL_PENDING) {
            current = if (!prefs.emailReady()) {
                current.copy(emailStatus = EMAIL_OFF, emailError = "Email is not set up")
            } else {
                try {
                    Mailer.send(
                        gmail = prefs.gmailAddress,
                        appPassword = prefs.appPassword,
                        to = prefs.recipient(),
                        subject = subject,
                        body = body,
                        attachment = item.photoPath?.let { File(it) },
                    )
                    current.copy(emailStatus = EMAIL_SENT, emailError = null)
                } catch (e: WrongLoginException) {
                    current.copy(emailStatus = EMAIL_FAILED, emailError = e.message)
                } catch (e: Exception) {
                    val msg = e.message ?: e.javaClass.simpleName
                    if (canRetry) {
                        retry = true
                        current.copy(emailError = "Retrying: $msg")
                    } else {
                        current.copy(emailStatus = EMAIL_FAILED, emailError = msg)
                    }
                }
            }
        }

        if (item.telegramStatus == EMAIL_PENDING) {
            current = if (!prefs.telegramReady()) {
                current.copy(telegramStatus = EMAIL_OFF, telegramError = "Telegram is not set up")
            } else {
                try {
                    sendTelegram(prefs, item, "$subject\n\n$body")
                    current.copy(telegramStatus = EMAIL_SENT, telegramError = null)
                } catch (e: TelegramSetupException) {
                    current.copy(telegramStatus = EMAIL_FAILED, telegramError = e.message)
                } catch (e: Exception) {
                    val msg = e.message ?: e.javaClass.simpleName
                    if (canRetry) {
                        retry = true
                        current.copy(telegramError = "Retrying: $msg")
                    } else {
                        current.copy(telegramStatus = EMAIL_FAILED, telegramError = msg)
                    }
                }
            }
        }

        dao.update(current)
        return if (retry) Result.retry() else Result.success()
    }

    private fun sendTelegram(prefs: Prefs, item: Intrusion, text: String) {
        val token = prefs.telegramToken
        val chat = prefs.telegramChatId
        val photo = item.photoPath?.let { File(it) }?.takeIf { it.exists() }
        if (photo != null) Telegram.sendPhoto(token, chat, photo, text) else Telegram.sendMessage(token, chat, text)
        val lat = item.latitude
        val lon = item.longitude
        if (lat != null && lon != null) {
            // A real map pin in the chat. Not critical: the link is already in the text.
            runCatching { Telegram.sendLocation(token, chat, lat, lon) }
        }
    }

    companion object {
        private const val KEY_ID = "id"
        private const val MAX_TRIES = 8

        fun enqueue(context: Context, intrusionId: Long) {
            val request = OneTimeWorkRequestBuilder<AlertWorker>()
                .setInputData(workDataOf(KEY_ID to intrusionId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("alert-$intrusionId", ExistingWorkPolicy.REPLACE, request)
        }

        /** Initial status for a new alert, per channel. */
        fun startStatus(ready: Boolean): String = if (ready) EMAIL_PENDING else EMAIL_OFF
    }
}
