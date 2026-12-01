package com.phoneguard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun EmailScreen(vm: GuardViewModel) {
    val savedGmail by vm.gmail.collectAsStateWithLifecycle()
    val savedSendTo by vm.sendTo.collectAsStateWithLifecycle()
    val savedOn by vm.emailOn.collectAsStateWithLifecycle()
    val hasPassword by vm.hasPassword.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val extra = LocalExtra.current

    var gmail by rememberSaveable { mutableStateOf(savedGmail) }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var sendTo by rememberSaveable { mutableStateOf(savedSendTo) }
    var on by rememberSaveable { mutableStateOf(savedOn) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(!hasPassword) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        ScreenHeader("Email alerts")
        SmallText("PhoneGuard sends the photo and location from your own Gmail. Free, no other service involved.")

        PCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Send email alerts", fontWeight = FontWeight.SemiBold)
                    SmallText("Waits for internet and retries if the phone is offline")
                }
                Switch(checked = on, onCheckedChange = { on = it; saved = false })
            }
        }

        PCard(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "How to get a Gmail App Password",
                    Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                TextButton(onClick = { showHelp = !showHelp }) { Text(if (showHelp) "Hide" else "Show") }
            }
            if (showHelp) {
                val steps = listOf(
                    "Open myaccount.google.com → Security.",
                    "Turn on 2-Step Verification (needed for App Passwords).",
                    "Search \"App passwords\" at the top of the page.",
                    "Create one named PhoneGuard. Google shows a 16-letter code.",
                    "Paste that code below. Your normal Gmail password will NOT work.",
                )
                steps.forEachIndexed { i, s ->
                    Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }

        OutlinedTextField(
            value = gmail,
            onValueChange = { gmail = it.trim(); saved = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Your Gmail address") },
            placeholder = { Text("name@gmail.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(14.dp),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; saved = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Gmail App Password (16 letters)") },
            placeholder = { Text(if (hasPassword) "Saved ••••  (type to change)" else "abcd efgh ijkl mnop") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(14.dp),
        )
        OutlinedTextField(
            value = sendTo,
            onValueChange = { sendTo = it.trim(); saved = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Send alerts to (optional)") },
            placeholder = { Text("Leave empty to send to the same Gmail") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(14.dp),
        )
        SmallText("Tip: use an email you can open on another phone or computer. If this phone is stolen, you can still see the alerts.")

        val gmailOk = gmail.contains("@")
        Button(
            onClick = {
                vm.saveEmail(gmail, password, sendTo, on)
                password = ""
                saved = true
            },
            enabled = gmailOk && (hasPassword || password.isNotBlank()),
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text(if (saved) "Saved ✓" else "Save", fontWeight = FontWeight.SemiBold) }

        OutlinedButton(
            onClick = { vm.sendTestEmail() },
            enabled = saved || (hasPassword && savedGmail.contains("@")),
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Send test email") }

        testResult?.let {
            val color = when {
                it.startsWith("✓") -> extra.ok
                it.startsWith("✗") -> extra.danger
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(it, color = color, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(24.dp))
    }
}
