package com.phoneguard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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

/** Alerts tab: Email and Telegram. Either one, or both, can be on. */
@Composable
fun AlertsScreen(vm: GuardViewModel) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        ScreenHeader("Alerts")
        SmallText("Where PhoneGuard sends the photo and location. Use one or both. Both are free.")
        TelegramSection(vm)
        Spacer(Modifier.height(4.dp))
        EmailSection(vm)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun HelpCard(title: String, steps: List<String>, startOpen: Boolean) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    PCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            TextButton(onClick = { open = !open }) { Text(if (open) "Hide" else "Show") }
        }
        if (open) {
            steps.forEachIndexed { i, s ->
                Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun ResultText(result: String?) {
    val extra = LocalExtra.current
    result?.let {
        val color = when {
            it.startsWith("✓") -> extra.ok
            it.startsWith("✗") -> extra.danger
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(it, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TelegramSection(vm: GuardViewModel) {
    val savedOn by vm.telegramOn.collectAsStateWithLifecycle()
    val savedChat by vm.telegramChatId.collectAsStateWithLifecycle()
    val hasToken by vm.hasTelegramToken.collectAsStateWithLifecycle()
    val result by vm.telegramResult.collectAsStateWithLifecycle()

    var on by rememberSaveable { mutableStateOf(savedOn) }
    var token by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }
    var chat by rememberSaveable { mutableStateOf(savedChat) }
    var saved by rememberSaveable { mutableStateOf(false) }

    SectionLabel("Telegram (instant)", Modifier.padding(start = 4.dp))
    PCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Send Telegram alerts", fontWeight = FontWeight.SemiBold)
                SmallText("Photo + map pin, arrives in seconds")
            }
            Switch(checked = on, onCheckedChange = { on = it; saved = false })
        }
    }
    HelpCard(
        "How to set up Telegram (2 minutes)",
        listOf(
            "In Telegram, search @BotFather (blue tick) and open it.",
            "Send /newbot. Give any name, then a username ending in \"bot\" (e.g. guru_phoneguard_bot).",
            "BotFather replies with a token like 123456:ABC-xyz… Copy it and paste it below.",
            "Tap the link to your new bot (t.me/…) and press Start.",
            "Come back here and tap \"Find my chat ID\", then Save and Send test.",
            "Tip: use Telegram on another phone too, so you still get alerts if this one is stolen.",
        ),
        startOpen = !hasToken,
    )
    OutlinedTextField(
        value = token,
        onValueChange = { token = it.trim(); saved = false },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Bot token") },
        placeholder = { Text(if (hasToken) "Saved ••••  (paste to change)" else "123456789:ABC…") },
        singleLine = true,
        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { TextButton(onClick = { showToken = !showToken }) { Text(if (showToken) "Hide" else "Show") } },
        shape = RoundedCornerShape(14.dp),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = chat,
            onValueChange = { chat = it.trim(); saved = false },
            modifier = Modifier.weight(1f),
            label = { Text("Chat ID") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { vm.findChatId(token) { found -> chat = found; saved = false } }) {
            Text("Find my\nchat ID", style = MaterialTheme.typography.labelMedium)
        }
    }
    Button(
        onClick = {
            vm.saveTelegram(token, chat, on)
            token = ""
            saved = true
        },
        enabled = chat.isNotBlank() && (hasToken || token.isNotBlank()),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text(if (saved) "Saved ✓" else "Save Telegram", fontWeight = FontWeight.SemiBold) }
    OutlinedButton(
        onClick = { vm.sendTestTelegram() },
        enabled = hasToken && savedChat.isNotBlank(),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text("Send test message") }
    ResultText(result)
}

@Composable
private fun EmailSection(vm: GuardViewModel) {
    val savedGmail by vm.gmail.collectAsStateWithLifecycle()
    val savedSendTo by vm.sendTo.collectAsStateWithLifecycle()
    val savedOn by vm.emailOn.collectAsStateWithLifecycle()
    val hasPassword by vm.hasPassword.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()

    var gmail by rememberSaveable { mutableStateOf(savedGmail) }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var sendTo by rememberSaveable { mutableStateOf(savedSendTo) }
    var on by rememberSaveable { mutableStateOf(savedOn) }
    var saved by rememberSaveable { mutableStateOf(false) }

    SectionLabel("Email", Modifier.padding(start = 4.dp))
    PCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Send email alerts", fontWeight = FontWeight.SemiBold)
                SmallText("From your own Gmail. Waits for internet and retries")
            }
            Switch(checked = on, onCheckedChange = { on = it; saved = false })
        }
    }
    HelpCard(
        "How to get a Gmail App Password",
        listOf(
            "Open myaccount.google.com → Security.",
            "Turn on 2-Step Verification (needed for App Passwords).",
            "Search \"App passwords\" at the top of the page.",
            "Create one named PhoneGuard. Google shows a 16-letter code.",
            "Paste that code below. Your normal Gmail password will NOT work.",
        ),
        startOpen = !hasPassword,
    )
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
        trailingIcon = { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") } },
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
    Button(
        onClick = {
            vm.saveEmail(gmail, password, sendTo, on)
            password = ""
            saved = true
        },
        enabled = gmail.contains("@") && (hasPassword || password.isNotBlank()),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text(if (saved) "Saved ✓" else "Save email", fontWeight = FontWeight.SemiBold) }
    OutlinedButton(
        onClick = { vm.sendTestEmail() },
        enabled = hasPassword && savedGmail.contains("@"),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text("Send test email") }
    ResultText(testResult)
}
