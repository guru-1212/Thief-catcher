package com.phoneguard.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoneguard.data.EMAIL_FAILED
import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.EMAIL_SENT
import com.phoneguard.data.Intrusion
import com.phoneguard.data.TRIGGER_LOW_BATTERY
import com.phoneguard.data.TRIGGER_TEST
import com.phoneguard.data.TRIGGER_UNLOCK_AFTER_FAIL
import com.phoneguard.data.TRIGGER_WRONG_PASSWORD
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFmt = SimpleDateFormat("d MMM yyyy · h:mm a", Locale.ENGLISH)

fun Intrusion.title(): String = when (trigger) {
    TRIGGER_TEST -> "Test photo"
    TRIGGER_UNLOCK_AFTER_FAIL -> "Unlocked after $failedAttempts wrong ${if (failedAttempts == 1) "try" else "tries"}"
    TRIGGER_LOW_BATTERY -> "Low battery" + (note?.let { " ($it)" } ?: "")
    else -> "Wrong password" + if (failedAttempts > 1) " ×$failedAttempts" else ""
}

/** Status of one channel ("Email" / "Telegram"), or null if that channel was not used. */
@Composable
fun channelChip(name: String, status: String?): Pair<String, Color>? {
    val extra = LocalExtra.current
    return when (status) {
        EMAIL_SENT -> "$name sent" to extra.ok
        EMAIL_PENDING -> "$name waiting" to extra.warn
        EMAIL_FAILED -> "$name failed" to extra.danger
        else -> null
    }
}

@Composable
fun alertChips(item: Intrusion): List<Pair<String, Color>> {
    val list = listOfNotNull(channelChip("Telegram", item.telegramStatus), channelChip("Email", item.emailStatus))
    return list.ifEmpty { listOf("Saved on phone" to MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
fun IntrusionRow(item: Intrusion, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.trigger == TRIGGER_LOW_BATTERY) {
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { Text("🔋") }
        } else {
            Photo(item.photoPath, Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), maxPx = 160)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.title(), fontWeight = FontWeight.SemiBold)
            SmallText(timeFmt.format(Date(item.time)) + if (item.latitude != null) " · 📍" else "")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                alertChips(item).forEach { (text, color) -> StatusChip(text, color) }
            }
        }
    }
}

@Composable
fun IntrudersScreen(vm: GuardViewModel, openItem: (Long) -> Unit) {
    val items by vm.intrusions.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                ScreenHeader("Intruders")
                SmallText("Every wrong unlock attempt that was caught. Photos stay on this phone.")
            }
        }
        if (items.isEmpty()) {
            item { PCard { SmallText("Nothing caught yet. Use \"Test now\" on the Home tab to try it.") } }
        }
        items(items, key = { it.id }) { item ->
            PCard(padding = 8.dp) { IntrusionRow(item) { openItem(item.id) } }
        }
    }
}

@Composable
fun IntruderDetailScreen(vm: GuardViewModel, id: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val flow = remember(id) { vm.observe(id) }
    val item by flow.collectAsStateWithLifecycle(initialValue = null)
    var confirmDelete by remember { mutableStateOf(false) }
    val extra = LocalExtra.current

    Scaffold { inner ->
        val it = item
        if (it == null) {
            Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.Center) { SmallText("Loading…") }
        } else {
            Column(
                Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenHeader(it.title(), onBack = onBack) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
                if (it.trigger != TRIGGER_LOW_BATTERY) {
                    Photo(
                        it.photoPath,
                        Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(18.dp)),
                        maxPx = 1200,
                    )
                }
                if (it.trigger == TRIGGER_UNLOCK_AFTER_FAIL) {
                    PCard(color = extra.dangerBg) {
                        Text(
                            "The phone was unlocked after wrong tries. If this was not you, someone may know your PIN: change it.",
                            color = extra.danger,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                PCard {
                    InfoRow("Time", timeFmt.format(Date(it.time)))
                    if (it.trigger == TRIGGER_WRONG_PASSWORD || it.trigger == TRIGGER_UNLOCK_AFTER_FAIL) {
                        InfoRow("Wrong attempts", it.failedAttempts.toString())
                    }
                    it.note?.let { n -> InfoRow("Note", n) }
                    InfoRow(
                        "Location",
                        if (it.latitude != null && it.longitude != null) {
                            "%.5f, %.5f".format(Locale.ENGLISH, it.latitude, it.longitude) +
                                (it.accuracyMeters?.let { a -> "\n±${a.toInt()} m" } ?: "")
                        } else {
                            "Not available"
                        },
                    )
                    val tg = channelChip("Telegram", it.telegramStatus)
                    InfoRow("Telegram", tg?.first ?: "Not used", tg?.second ?: MaterialTheme.colorScheme.onSurfaceVariant)
                    it.telegramError?.let { err -> SmallText(err, Modifier.padding(top = 2.dp, bottom = 4.dp), color = extra.danger) }
                    val em = channelChip("Email", it.emailStatus)
                    InfoRow("Email", em?.first ?: "Not used", em?.second ?: MaterialTheme.colorScheme.onSurfaceVariant)
                    it.emailError?.let { err -> SmallText(err, Modifier.padding(top = 2.dp), color = extra.danger) }
                }
                it.mapsLink()?.let { link ->
                    Button(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("📍  Open in Maps") }
                }
                val notDelivered = listOf(it.emailStatus, it.telegramStatus)
                    .none { s -> s == EMAIL_SENT || s == EMAIL_PENDING } ||
                    it.emailStatus == EMAIL_FAILED || it.telegramStatus == EMAIL_FAILED
                if (notDelivered) {
                    val ready = vm.prefs.anyAlertReady()
                    OutlinedButton(
                        onClick = { vm.resend(it) },
                        enabled = ready,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(if (ready) "Send alert again" else "Set up Telegram or email to send this") }
                }
                Spacer(Modifier.height(24.dp))
            }

            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("Delete this photo?") },
                    text = { Text("The photo and its details will be removed from this phone.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDelete = false
                            vm.delete(it)
                            onBack()
                        }) { Text("Delete") }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
                )
            }
        }
    }
}
