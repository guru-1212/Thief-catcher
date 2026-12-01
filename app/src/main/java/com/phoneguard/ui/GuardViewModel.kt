package com.phoneguard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phoneguard.GuardApp
import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.EmailWorker
import com.phoneguard.data.Intrusion
import com.phoneguard.data.Mailer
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
    val emailOn = MutableStateFlow(prefs.emailOn)
    val gmail = MutableStateFlow(prefs.gmailAddress)
    val sendTo = MutableStateFlow(prefs.sendTo)
    val hasPassword = MutableStateFlow(prefs.hasAppPassword)
    val testResult = MutableStateFlow<String?>(null)

    fun observe(id: Long): Flow<Intrusion?> = dao.observe(id)

    fun setProtection(on: Boolean) {
        prefs.protectionOn = on
        protectionOn.value = on
    }

    fun setThreshold(n: Int) {
        prefs.threshold = n
        threshold.value = prefs.threshold
    }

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
            val msg = withContext(Dispatchers.IO) {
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
            testResult.value = msg
        }
    }

    fun resend(item: Intrusion) {
        viewModelScope.launch {
            dao.update(item.copy(emailStatus = EMAIL_PENDING, emailError = null))
            EmailWorker.enqueue(getApplication<Application>(), item.id)
        }
    }

    fun delete(item: Intrusion) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { item.photoPath?.let { File(it).delete() } }
            dao.delete(item.id)
        }
    }
}
