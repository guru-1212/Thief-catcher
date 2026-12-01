package com.phoneguard.ui

import android.content.Intent
import android.net.Uri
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
import com.phoneguard.data.EMAIL_OFF
import com.phoneguard.data.EMAIL_PENDING
import com.phoneguard.data.EMAIL_SENT
import com.phoneguard.data.Intrusion
import com.phoneguard.data.TRIGGER_TEST
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFmt = SimpleDateFormat("d MMM yyyy · h:mm a", Locale.ENGLISH)

fun Intrusion.title(): String = if (trigger == TRIGGER_TEST) "Test photo" else
    "Wrong password" + if (failedAttempts > 1) " ×$failedAttempts" else ""

@Composable
fun emailChip(item: Intrusion): Pair<String, Color> {
    val extra = LocalExtra.current
    return when (item.emailStatus) {
        EMAIL_SENT -> "Email sent" to extra.ok
        EMAIL_PENDING -> "Email waiting" to extra.warn
        EMAIL_FAILED -> "Email failed" to extra.danger
        else -> "Saved on phone" to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun IntrusionRow(item: Intrusion, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Photo(item.photoPath, Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), maxPx = 160)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.title(), fontWeight = FontWeight.SemiBold)
            SmallText(timeFmt.format(Date(item.time)))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val (text, color) = emailChip(item)
                StatusChip(text, color)
                SmallText(if (item.latitude != null) "📍 Location" else "No location")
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
                Photo(
                    it.photoPath,
                    Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(18.dp)),
                    maxPx = 1200,
                )
                PCard {
                    InfoRow("Time", timeFmt.format(Date(it.time)))
                    if (it.trigger != TRIGGER_TEST) InfoRow("Wrong attempts", it.failedAttempts.toString())
                    InfoRow(
                        "Location",
                        if (it.latitude != null && it.longitude != null) {
                            "%.5f, %.5f".format(Locale.ENGLISH, it.latitude, it.longitude) +
                                (it.accuracyMeters?.let { a -> "\n±${a.toInt()} m" } ?: "")
                        } else {
                            "Not available"
                        },
                    )
                    val (text, color) = emailChip(it)
                    InfoRow("Email", text, color)
                    it.emailError?.let { err -> SmallText(err, Modifier.padding(top = 4.dp), color = extra.danger) }
                }
                it.mapsLink()?.let { link ->
                    Button(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("📍  Open in Maps") }
                }
                if (it.emailStatus == EMAIL_FAILED || it.emailStatus == EMAIL_OFF) {
                    OutlinedButton(
                        onClick = { vm.resend(it) },
                        enabled = vm.prefs.emailReady(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(if (vm.prefs.emailReady()) "Send email again" else "Set up email to send this") }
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
