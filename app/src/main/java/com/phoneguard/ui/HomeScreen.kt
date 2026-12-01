package com.phoneguard.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoneguard.R
import com.phoneguard.capture.CaptureActivity
import com.phoneguard.capture.GuardAdminReceiver
import com.phoneguard.capture.LocationHelper
import com.phoneguard.data.LOW_BATTERY_AFTER_ALERT
import com.phoneguard.data.LOW_BATTERY_ALWAYS
import com.phoneguard.data.LOW_BATTERY_OFF
import com.phoneguard.data.TRIGGER_TEST

/** Everything the app needs, checked fresh each time the screen is shown. */
data class SetupState(
    val screenLock: Boolean,
    val admin: Boolean,
    val camera: Boolean,
    val overlay: Boolean,
    val location: Boolean,
    val backgroundLocation: Boolean,
    val battery: Boolean,
    val alerts: Boolean,
) {
    val requiredDone: Boolean get() = screenLock && admin && camera && overlay
}

fun readSetup(context: Context, alertsReady: Boolean): SetupState {
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val dpm = context.getSystemService(DevicePolicyManager::class.java)
    val km = context.getSystemService(KeyguardManager::class.java)
    val pm = context.getSystemService(PowerManager::class.java)
    return SetupState(
        screenLock = km?.isDeviceSecure == true,
        admin = dpm?.isAdminActive(GuardAdminReceiver.component(context)) == true,
        camera = granted(Manifest.permission.CAMERA),
        overlay = Settings.canDrawOverlays(context),
        location = LocationHelper.hasForeground(context),
        backgroundLocation = LocationHelper.hasBackground(context),
        battery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true,
        alerts = alertsReady,
    )
}

@Composable
fun HomeScreen(vm: GuardViewModel, openEmail: () -> Unit, openIntruders: () -> Unit, openItem: (Long) -> Unit) {
    val context = LocalContext.current
    val protectionOn by vm.protectionOn.collectAsStateWithLifecycle()
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val emailOn by vm.emailOn.collectAsStateWithLifecycle()
    val telegramOn by vm.telegramOn.collectAsStateWithLifecycle()
    val unlockAlertOn by vm.unlockAlertOn.collectAsStateWithLifecycle()
    val lowBatteryMode by vm.lowBatteryMode.collectAsStateWithLifecycle()
    val items by vm.intrusions.collectAsStateWithLifecycle()
    val extra = LocalExtra.current
    val cs = MaterialTheme.colorScheme

    // Re-check permissions when coming back from the phone's Settings.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val setup = remember(refresh, emailOn, telegramOn) { readSetup(context, vm.prefs.anyAlertReady()) }
    val active = protectionOn && setup.requiredDone

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh++
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("PhoneGuard") }

        // Big status card
        item {
            val bg = if (active) cs.primary else cs.surface
            val fg = if (active) cs.onPrimary else cs.onSurface
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg)
                    .then(if (active) Modifier else Modifier.border(1.dp, cs.outlineVariant, RoundedCornerShape(20.dp)))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape)
                            .background(if (active) Color.White.copy(alpha = 0.18f) else cs.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (active) "🛡️" else "⚠️", fontSize = 24.sp) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (active) "Protection is ON" else "Protection is OFF",
                            color = fg,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            when {
                                !setup.requiredDone -> "Finish the setup below to turn it on"
                                active -> "A photo is taken after $threshold wrong ${if (threshold == 1) "attempt" else "attempts"}"
                                else -> "Turn on to catch wrong unlock attempts"
                            },
                            color = fg.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = active,
                        enabled = setup.requiredDone,
                        onCheckedChange = { vm.setProtection(it) },
                        colors = if (active) {
                            SwitchDefaults.colors(checkedThumbColor = cs.primary, checkedTrackColor = Color.White)
                        } else {
                            SwitchDefaults.colors()
                        },
                    )
                }
                if (active && !setup.alerts) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Photos are saved on the phone. Set up Telegram or email to also get them on another device.",
                        color = fg.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // Setup checklist
        item {
            PCard(padding = 6.dp) {
                SectionLabel("Setup", Modifier.padding(start = 10.dp, top = 8.dp, bottom = 2.dp))
                SetupRow(
                    done = setup.screenLock, required = true,
                    title = "Screen lock (PIN / pattern)",
                    subtitle = "Without a lock there is no wrong password to catch",
                    action = "Open",
                ) { openSettings(context, Settings.ACTION_SECURITY_SETTINGS) }
                Divider()
                SetupRow(
                    done = setup.admin, required = true,
                    title = "Watch wrong unlocks",
                    subtitle = "Device admin: only sees failed attempts, cannot lock or wipe",
                    action = "Allow",
                ) {
                    val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, GuardAdminReceiver.component(context))
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.admin_explanation))
                    safeStart(context, i)
                }
                Divider()
                SetupRow(
                    done = setup.camera, required = true,
                    title = "Camera",
                    subtitle = "To take the photo",
                    action = "Allow",
                ) { permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA)) }
                Divider()
                SetupRow(
                    done = setup.overlay, required = true,
                    title = "Show over lock screen",
                    subtitle = "\"Display over other apps\": lets the hidden camera open at the lock screen",
                    action = "Allow",
                ) {
                    safeStart(
                        context,
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                    )
                }
                Divider()
                SetupRow(
                    done = setup.location, required = false,
                    title = "Location",
                    subtitle = "Adds a Google Maps link to the alert",
                    action = "Allow",
                ) {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }
                Divider()
                if (lowBatteryMode != LOW_BATTERY_OFF) {
                    SetupRow(
                        done = setup.backgroundLocation, required = false,
                        title = "Location \"all the time\"",
                        subtitle = "Lets the low-battery alert include the location",
                        action = "Allow",
                    ) {
                        if (!setup.location) {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                            Toast.makeText(context, "Allow location first, then tap again", Toast.LENGTH_LONG).show()
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            Toast.makeText(context, "Choose \"Allow all the time\"", Toast.LENGTH_LONG).show()
                            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                        }
                    }
                    Divider()
                }
                SetupRow(
                    done = setup.alerts, required = false,
                    title = "Telegram / email alerts",
                    subtitle = "Photo + location sent to another device",
                    action = "Set up",
                ) { openEmail() }
                Divider()
                SetupRow(
                    done = setup.battery, required = false,
                    title = "No battery restrictions",
                    subtitle = "Stops the phone from closing PhoneGuard in the background",
                    action = "Allow",
                ) { requestBatteryExemption(context) }
            }
        }

        item {
            PCard(color = extra.warnBg) {
                Text("Xiaomi, Redmi, Oppo, Vivo, Realme phones", fontWeight = FontWeight.SemiBold, color = extra.warn)
                SmallText(
                    "Also open App info → Other permissions and allow \"Show on lock screen\" and " +
                        "\"Display pop-up windows while running in the background\". Then press Test below with the screen locked.",
                    color = extra.warn,
                )
                TextButton(onClick = {
                    safeStart(
                        context,
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    )
                }) { Text("Open App info") }
            }
        }

        // Threshold
        item {
            PCard {
                Text("Take a photo after", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        Pill("$n wrong ${if (n == 1) "try" else "tries"}", threshold == n) { vm.setThreshold(n) }
                    }
                }
            }
        }

        // Extra alerts
        item {
            PCard {
                Text("Extra alerts", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Unlocked after wrong tries")
                        SmallText(
                            "Photo + alert if the phone is unlocked right after $threshold or more wrong " +
                                "${if (threshold == 1) "try" else "tries"} (PIN / pattern unlock only)",
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = unlockAlertOn, onCheckedChange = { vm.setUnlockAlert(it) })
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = cs.outlineVariant)
                Text("Low battery (10%): send last location")
                SmallText("Thieves often let the battery die. Checked every 15 minutes.")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Off", lowBatteryMode == LOW_BATTERY_OFF) { vm.setLowBatteryMode(LOW_BATTERY_OFF) }
                    Pill("After an alert", lowBatteryMode == LOW_BATTERY_AFTER_ALERT) {
                        vm.setLowBatteryMode(LOW_BATTERY_AFTER_ALERT)
                    }
                    Pill("Always", lowBatteryMode == LOW_BATTERY_ALWAYS) { vm.setLowBatteryMode(LOW_BATTERY_ALWAYS) }
                }
                Spacer(Modifier.height(6.dp))
                SmallText(
                    when (lowBatteryMode) {
                        LOW_BATTERY_AFTER_ALERT -> "Only within 24 hours after a wrong-password alert, so you are not alerted every day."
                        LOW_BATTERY_ALWAYS -> "Every time the battery drops to 10% (once per charge)."
                        else -> "Off."
                    },
                )
            }
        }

        // Test
        item {
            PCard {
                Text("Test it", fontWeight = FontWeight.SemiBold)
                SmallText("Takes a photo now (and emails it, if email is set up). Look at the front camera.")
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (!setup.camera) {
                            Toast.makeText(context, "Allow Camera first", Toast.LENGTH_SHORT).show()
                        } else {
                            context.startActivity(CaptureActivity.intent(context, TRIGGER_TEST, 0))
                            Toast.makeText(context, "Taking a test photo…", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("📸  Test now") }
            }
        }

        // Recent
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                if (items.isNotEmpty()) TextButton(onClick = openIntruders) { Text("See all") }
            }
        }
        item {
            PCard(padding = 10.dp) {
                if (items.isEmpty()) {
                    SmallText("No one has tried to unlock your phone yet.", Modifier.padding(4.dp))
                } else {
                    items.take(3).forEach { IntrusionRow(it) { openItem(it.id) } }
                }
            }
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun SetupRow(done: Boolean, required: Boolean, title: String, subtitle: String, action: String, onClick: () -> Unit) {
    val extra = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = when {
            done -> extra.ok
            required -> extra.danger
            else -> extra.warn
        }
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) { Text(if (done) "✓" else "!", color = color, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title + if (!required) "  (optional)" else "", fontWeight = FontWeight.SemiBold)
            SmallText(subtitle)
        }
        if (!done) {
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(action) }
        }
    }
}

private fun safeStart(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Could not open this setting on your phone", Toast.LENGTH_SHORT).show()
    }
}

private fun openSettings(context: Context, action: String) = safeStart(context, Intent(action))

@SuppressLint("BatteryLife")
private fun requestBatteryExemption(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
        )
    } catch (e: ActivityNotFoundException) {
        openSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }
}
