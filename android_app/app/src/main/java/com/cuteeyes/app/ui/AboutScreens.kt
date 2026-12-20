package com.cuteeyes.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cuteeyes.app.IrisNotificationListener
import com.cuteeyes.app.Updater
import kotlinx.coroutines.delay

private fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

/** Everything IRIS can ask for: (granted, required?) */
private fun permissionStates(ctx: Context): List<Pair<Boolean, Boolean>> = listOf(
    hasBlePermissions(ctx) to true,
    (Build.VERSION.SDK_INT < 33 || has(ctx, Manifest.permission.POST_NOTIFICATIONS)) to true,
    IrisNotificationListener.isEnabled(ctx) to true,
    ignoringBatteryOptimizations(ctx) to true,
    has(ctx, Manifest.permission.RECORD_AUDIO) to false,
    Updater.canInstall() to false,
)

/** "4 of 6 allowed" */
fun permissionSummary(ctx: Context): Pair<Int, Int> = permissionStates(ctx).let { l -> l.count { it.first } to l.size }

@Composable
fun PermissionsPage(back: () -> Unit) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var restrictedHelp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {                         // re-check when coming back from Android's settings
        while (true) {
            delay(1500)
            tick++
        }
    }
    val askBle = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val askOne = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val states = remember(tick) { permissionStates(ctx) }
    val granted = states.count { it.first }
    val requiredMissing = states.count { it.second && !it.first }

    PageList("Permissions", back, "What IRIS needs on this phone, and why. Nothing here sends your data anywhere else.") {
        item {
            IrisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(76.dp)) {
                            val sw = 9.dp.toPx()
                            val r = size.minDimension / 2 - sw / 2
                            val tl = Offset(center.x - r, center.y - r)
                            drawArc(th.card2, 0f, 360f, false, tl, Size(r * 2, r * 2), style = Stroke(sw))
                            drawArc(if (requiredMissing == 0) th.good else th.warn, -90f, 360f * granted / states.size, false, tl, Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
                        }
                        Text("$granted/${states.size}", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(if (requiredMissing == 0) "All set" else "$requiredMissing needed", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(if (requiredMissing == 0) "IRIS has everything it needs." else "Tap Allow on the ones marked Needed.", color = th.dim, fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            PermRow("📡", "Bluetooth (Nearby devices)", "To find IRIS and talk to it.", states[0].first, true) { askBle.launch(blePermissions()) }
        }
        item {
            PermRow("🔔", "Notifications", "For alerts: battery, finished prints, updates, focus breaks.", states[1].first, true) {
                if (Build.VERSION.SDK_INT >= 33) askOne.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        item {
            PermRow("📨", "Notification access", "To show your messages, calls and music on IRIS.", states[2].first, true) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            if (!states[2].first) {
                Text(
                    "Greyed out or \"Restricted setting\"? Tap here", color = th.accent, fontSize = 12.sp,
                    modifier = Modifier.clickable { restrictedHelp = true }.padding(start = 16.dp, top = 4.dp),
                )
            }
        }
        item {
            PermRow("🔋", "Run in the background", "So the phone doesn't close IRIS's connection to save battery.", states[3].first, true) {
                try {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                } catch (e: Exception) {
                    ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }
        item {
            PermRow("🎙️", "Microphone (optional)", "Only for \"Dance to the beat\". Nothing is recorded.", states[4].first, false) {
                askOne.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        item {
            PermRow("📦", "Install updates (optional)", "So the app can install its own updates (Android still asks you).", states[5].first, false) {
                Updater.openInstallPermission(ctx)
            }
        }
        item {
            SoftButton("Open IRIS in Android settings", Modifier.fillMaxWidth()) {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            }
        }
    }
    if (restrictedHelp) RestrictedHelp { restrictedHelp = false }
}

@Composable
private fun PermRow(emoji: String, title: String, why: String, granted: Boolean, required: Boolean, onAllow: () -> Unit) {
    val th = LocalAppTheme.current
    IrisCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge(emoji, 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(why, color = th.dim, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(th.good.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text("✓ Allowed", color = th.good, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (required) "Needed" else "Optional", color = if (required) th.warn else th.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(th.accent).clickable { onAllow() }.padding(horizontal = 14.dp, vertical = 7.dp),
                    ) { Text("Allow", color = th.onAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
