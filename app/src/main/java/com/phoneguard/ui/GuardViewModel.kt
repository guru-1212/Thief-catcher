package com.phoneguard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phoneguard.GuardApp
import com.phoneguard.data.AlertWorker
import com.phoneguard.data.BatteryWorker
import com.phoneguard.data.EMAIL_FAILED
import com.phoneguard.data.EMAIL_OFF
import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.Intrusion
import com.phoneguard.data.Mailer
import com.phoneguard.data.Telegram
import com.phoneguard.data.TelegramSetupException
import com.phoneguard.data.WrongLoginException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class GuardViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GuardApp
    val prefs = app.prefs
    private val dao = app.db.intrusions()

    val intrusions: StateFlow<List<Intrusion>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val protectionOn = MutableStateFlow(prefs.protectionOn)
    val threshold = MutableStateFlow(prefs.threshold)
    val unlockAlertOn = MutableStateFlow(prefs.unlockAlertOn)
    val lowBatteryMode = MutableStateFlow(prefs.lowBatteryMode)

    val emailOn = MutableStateFlow(prefs.emailOn)
    val gmail = MutableStateFlow(prefs.gmailAddress)
    val sendTo = MutableStateFlow(prefs.sendTo)
    val hasPassword = MutableStateFlow(prefs.hasAppPassword)
    val testResult = MutableStateFlow<String?>(null)

    val telegramOn = MutableStateFlow(prefs.telegramOn)
    val telegramChatId = MutableStateFlow(prefs.telegramChatId)
    val hasTelegramToken = MutableStateFlow(prefs.hasTelegramToken)
    val telegramResult = MutableStateFlow<String?>(null)

    fun observe(id: Long): Flow<Intrusion?> = dao.observe(id)

    fun setProtection(on: Boolean) {
        prefs.protectionOn = on
        protectionOn.value = on
    }

    fun setThreshold(n: Int) {
        prefs.threshold = n
        threshold.value = prefs.threshold
    }

    fun setUnlockAlert(on: Boolean) {
        prefs.unlockAlertOn = on
        unlockAlertOn.value = on
    }

    fun setLowBatteryMode(mode: String) {
        prefs.lowBatteryMode = mode
        prefs.lowBatterySent = false
        lowBatteryMode.value = mode
        BatteryWorker.sync(getApplication<Application>())
    }

    // ---- Email ----
    fun saveEmail(gmailAddress: String, newPassword: String, sendToAddress: String, on: Boolean) {
        prefs.gmailAddress = gmailAddress
        if (newPassword.isNotBlank()) prefs.appPassword = newPassword
        prefs.sendTo = sendToAddress
        prefs.emailOn = on
        gmail.value = prefs.gmailAddress
        sendTo.value = prefs.sendTo
        emailOn.value = on
        hasPassword.value = prefs.hasAppPassword
    }

    /** Sends a plain test email straight away (no photo) to check the Gmail login. */
    fun sendTestEmail() {
        testResult.value = "Sending…"
        viewModelScope.launch {
            testResult.value = withContext(Dispatchers.IO) {
                try {
                    Mailer.send(
                        gmail = prefs.gmailAddress,
                        appPassword = prefs.appPassword,
                        to = prefs.recipient(),
                        subject = "PhoneGuard: email works",
                        body = "Your PhoneGuard email alerts are set up correctly.",
                        attachment = null,
                    )
                    "✓ Sent to ${prefs.recipient()}. Check the inbox (and Spam)."
                } catch (e: WrongLoginException) {
                    "✗ ${e.message}"
                } catch (e: Exception) {
                    "✗ Could not send: ${e.message ?: e.javaClass.simpleName}. Check the internet connection."
                }
            }
        }
    }

    // ---- Telegram ----
    fun saveTelegram(newToken: String, chatId: String, on: Boolean) {
        if (newToken.isNotBlank()) prefs.telegramToken = newToken
        prefs.telegramChatId = chatId
        prefs.telegramOn = on
        telegramOn.value = on
        telegramChatId.value = prefs.telegramChatId
        hasTelegramToken.value = prefs.hasTelegramToken
    }

    /** Reads the chat ID from the last message sent to the bot. [tokenOverride] = token typed but not saved yet. */
    fun findChatId(tokenOverride: String, onFound: (String) -> Unit) {
        val token = tokenOverride.trim().ifBlank { prefs.telegramToken }
        if (token.isBlank()) {
            telegramResult.value = "✗ Paste the bot token first."
            return
        }
        telegramResult.value = "Looking for your chat…"
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { Telegram.findChatId(token) } }
            result.onSuccess { id ->
                if (id == null) {
                    telegramResult.value = "✗ No message found. Open your bot in Telegram, press Start (or send \"hi\"), then try again."
                } else {
                    onFound(id)
                    telegramResult.value = "✓ Found your chat ID. Press Save."
                }
            }.onFailure { e ->
                telegramResult.value = "✗ ${e.message ?: "Could not reach Telegram. Check the internet connection."}"
            }
        }
    }

    fun sendTestTelegram() {
        telegramResult.value = "Sending…"
        viewModelScope.launch {
            telegramResult.value = withContext(Dispatchers.IO) {
                try {
                    Telegram.sendMessage(
                        prefs.telegramToken,
                        prefs.telegramChatId,
                        "✅ PhoneGuard: Telegram alerts are set up correctly.",
                    )
                    "✓ Sent. Check your Telegram."
                } catch (e: TelegramSetupException) {
                    "✗ ${e.message}"
                } catch (e: Exception) {
                    "✗ Could not send: ${e.message ?: e.javaClass.simpleName}. Check the internet connection."
                }
            }
        }
    }

    // ---- Intruder records ----
    /** Sends again on every channel that failed or was not set up at the time. */
    fun resend(item: Intrusion) {
        viewModelScope.launch {
            fun again(status: String?, ready: Boolean): String? =
                if ((status == EMAIL_FAILED || status == EMAIL_OFF || status == null) && ready) EMAIL_PENDING else status
            val updated = item.copy(
                emailStatus = again(item.emailStatus, prefs.emailReady()) ?: EMAIL_OFF,
                emailError = null,
                telegramStatus = again(item.telegramStatus, prefs.telegramReady()),
                telegramError = null,
            )
            dao.update(updated)
            AlertWorker.enqueue(getApplication<Application>(), item.id)
        }
    }

    fun delete(item: Intrusion) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { item.photoPath?.let { File(it).delete() } }
            dao.delete(item.id)
        }
    }
}
