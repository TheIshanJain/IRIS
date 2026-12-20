package com.cuteeyes.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cuteeyes.app.BambuWatcher
import com.cuteeyes.app.DevGate
import com.cuteeyes.app.Iris
import com.cuteeyes.app.IrisNotificationListener
import com.cuteeyes.app.Stage
import com.cuteeyes.app.Updater
import kotlinx.coroutines.delay
import org.json.JSONObject

private enum class DevPanel(val label: String) {
    Overview("📈 Overview"),
    Info("📋 Device"),
    Link("🔗 Link"),
    Sensors("📳 Sensors"),
    Expressions("👀 Expressions"),
    Firmware("📦 Firmware"),
    Logs("📜 Logs"),
    Report("🧾 Report"),
    Security("🛡️ Security"),
}

/**
 * Developer area. Three gates in a row: this phone's screen lock, IRIS's developer login,
 * then the tools. See DevGate for all the protections.
 */
@Composable
fun DevScreen() {
    val ctx = LocalContext.current
    val phoneOk by DevGate.phoneOk.collectAsState()
    val unlocked by Iris.devUnlocked.collectAsState()

    // no screenshots / screen recording / recents preview while anything here is open
    DisposableEffect(Unit) {
        val w = (ctx as? Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            DevGate.lock("left the developer area")
        }
    }
    // lock when the app goes to the background (except while we opened a file picker / share sheet)
    val owner = ctx as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && !DevGate.allowLeave) DevGate.lock("app in background")
            if (e == Lifecycle.Event.ON_START) DevGate.allowLeave = false
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }

    when {
        !phoneOk -> PhoneGate()
        !unlocked -> DevLogin()
        else -> DevArea()
    }
}

// ====================================================================== gate 1: this phone's lock

@Composable
private fun PhoneGate() {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val km = remember { ctx.getSystemService(KeyguardManager::class.java) }
    var msg by remember { mutableStateOf<String?>(null) }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            DevGate.phoneOk.value = true
            DevGate.log("Phone lock confirmed")
        } else msg = "Not confirmed"
    }
    fun ask() {
        msg = null
        val k = km
        if (k == null || !k.isDeviceSecure) {
            msg = "Set a screen lock (PIN, pattern or fingerprint) on this phone first."
            return
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val executor = ContextCompat.getMainExecutor(ctx)
            val b = BiometricPrompt.Builder(ctx).setTitle("Developer area").setSubtitle("Confirm it's you")
            if (Build.VERSION.SDK_INT >= 30) {
                b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            } else {
                @Suppress("DEPRECATION")
                b.setDeviceCredentialAllowed(true)
            }
            b.build().authenticate(CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    DevGate.phoneOk.value = true
                    DevGate.log("Phone lock confirmed")
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    msg = errString?.toString() ?: "Not confirmed"
                }
            })
        } else {
            @Suppress("DEPRECATION")
            val i = k.createConfirmDeviceCredentialIntent("Developer area", "Confirm it's you")
            if (i != null) {
                DevGate.allowLeave = true
                legacy.launch(i)
            } else msg = "Set a screen lock on this phone first."
        }
    }
    LaunchedEffect(Unit) { ask() }
    GateLayout("🔐", "Confirm it's you", "Your phone's screen lock protects this area.") {
        msg?.let { Text(it, color = th.warn, fontSize = 13.sp, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Unlock with this phone") { ask() }
        if (km?.isDeviceSecure != true) {
            Spacer(Modifier.height(8.dp))
            SoftButton("Open security settings", Modifier.fillMaxWidth()) { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
        }
    }
}

@Composable
private fun GateLayout(icon: String, title: String, sub: String, content: @Composable () -> Unit) {
    val th = LocalAppTheme.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(icon, fontSize = 46.sp)
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(sub, color = th.dim, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        content()
    }
}

// ====================================================================== gate 2: IRIS's developer login

@Composable
private fun DevLogin() {
    val th = LocalAppTheme.current
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val lockedUntil by DevGate.lockedUntil.collectAsState()
    val wait = (lockedUntil - now).coerceAtLeast(0L)
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = th.accent, unfocusedBorderColor = th.dim.copy(alpha = 0.5f), cursorColor = th.accent)
    val noHints = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)
    GateLayout("🔒", "Developer login", "Checked by IRIS itself. Nothing is saved on this phone.") {
        if (wait > 0) {
            Text("Too many wrong tries. Try again in ${wait / 60_000}:${"%02d".format(wait / 1000 % 60)}", color = th.bad, textAlign = TextAlign.Center)
        } else {
            OutlinedTextField(
                user, { user = it }, placeholder = { Text("Username", color = th.dim) }, singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), colors = colors, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                pass, { pass = it }, placeholder = { Text("Password", color = th.dim) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = noHints, colors = colors, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Unlock", enabled = user.isNotBlank() && pass.isNotBlank()) {
                Iris.devLogin(user.trim(), pass)
                pass = ""
            }
        }
    }
}

// ====================================================================== the tools

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevArea() {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    var panel by remember { mutableStateOf(DevPanel.Overview) }
    val d by Iris.devStatus.collectAsState()
    val cat by Iris.expressions.collectAsState()
    val logs by Iris.logs.collectAsState()
    val fw by Iris.fwProgress.collectAsState()
    val autoLock by DevGate.autoLockMin.collectAsState()
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val history = remember { mutableMapOf<String, MutableList<Float>>() }
    var historyTick by remember { mutableStateOf(0) }

    // live refresh + idle lock
    LaunchedEffect(panel) {
        while (true) {
            if (panel == DevPanel.Logs) Iris.devPollLog() else Iris.devRefresh()
            if (System.currentTimeMillis() - lastTouch > autoLock * 60_000L) DevGate.lock("idle ${autoLock} min")
            delay(if (panel == DevPanel.Logs) 1000 else 2000)
        }
    }
    // keep a few minutes of numbers for the graphs
    LaunchedEffect(d) {
        val o = d ?: return@LaunchedEffect
        fun add(k: String, v: Double) {
            val l = history.getOrPut(k) { mutableListOf() }
            l.add(v.toFloat())
            if (l.size > 150) l.removeAt(0)
        }
        add("heap", o.optLong("heap") / 1024.0)
        add("temp", o.optDouble("temp"))
        add("batV", o.optDouble("batV"))
        if (o.optString("ip").isNotEmpty()) add("rssi", o.optInt("rssi").toDouble())
        add("g", o.optDouble("g"))
        historyTick++
    }

    val pickFirmware = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null) Iris.say("Couldn't read that file")
            else confirm = "Send this firmware (${bytes.size / 1024} KB) to IRIS?" to {
                DevGate.log("Firmware upload (${bytes.size / 1024} KB)")
                Iris.uploadFirmware(bytes)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    lastTouch = System.currentTimeMillis()
                }
            }
        },
    ) {
        // panel chips + lock
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DevPanel.entries.forEach { p -> Chip(p.label, selected = p == panel) { panel = p } }
            Chip("🔒 Lock") { DevGate.lock("locked by hand") }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val o = d
            when (panel) {
                DevPanel.Overview -> {
                    item { SelfTest(o) }
                    item(key = "graphs$historyTick") {
                        IrisCard {
                            Text("Live (last few minutes)", fontWeight = FontWeight.Bold)
                            Spark("Free heap", history["heap"], "KB", th.accent)
                            Spark("Chip temperature", history["temp"], "°C", Color(0xFFFF9A3C))
                            Spark("Battery", history["batV"], "V", Color(0xFF3DDCB0))
                            Spark("Wi-Fi signal", history["rssi"], "dBm", Color(0xFF46A8FF))
                            Spark("Motion |a|", history["g"], "g", Color(0xFFFFC94A))
                        }
                    }
                }

                DevPanel.Info -> {
                    if (o == null) item { Text("Loading...", color = th.dim) }
                    else {
                        item {
                            IrisCard {
                                Text("Device", fontWeight = FontWeight.Bold)
                                InfoRow("Name", o.optString("name"))
                                InfoRow("Firmware", "v" + o.optString("fw"))
                                InfoRow("Uptime", uptime(o.optLong("uptime")))
                                InfoRow("Free heap", "${o.optLong("heap") / 1024} KB (min ${o.optLong("minHeap") / 1024} KB)")
                                InfoRow("Free PSRAM", "${o.optLong("psram") / 1024} KB")
                                InfoRow("Chip temp", String.format("%.1f °C", o.optDouble("temp")))
                                InfoRow("Last reset", o.optString("reset"))
                                InfoRow("Core / IDF", o.optString("sdk"))
                                InfoRow("Trusted phones", o.optInt("trusted").toString())
                            }
                        }
                        item {
                            IrisCard {
                                Text("Wi-Fi", fontWeight = FontWeight.Bold)
                                InfoRow("State", o.optString("wifi"))
                                InfoRow("Network", o.optString("ssid").ifEmpty { "-" })
                                InfoRow("IP", o.optString("ip").ifEmpty { "-" })
                                InfoRow("Signal", if (o.optString("ip").isNotEmpty()) "${o.optInt("rssi")} dBm" else "-")
                                InfoRow("MAC", o.optString("mac"))
                            }
                        }
                        item {
                            IrisCard {
                                Text("Time, place, weather", fontWeight = FontWeight.Bold)
                                InfoRow("Time zone", o.optString("tz"))
                                InfoRow("Location", o.optString("loc").ifEmpty { "unknown" })
                                InfoRow("Weather age", o.optInt("wxAge").let { if (it < 0) "-" else "$it s" })
                                if (o.optString("wxErr").isNotEmpty()) InfoRow("Last error", o.optString("wxErr"))
                                InfoRow("Cloud update", o.optString("otaState") + " " + o.optString("otaMsg"))
                            }
                        }
                        item {
                            IrisCard {
                                Text("Display", fontWeight = FontWeight.Bold)
                                InfoRow("Screen", o.optString("screen"))
                                InfoRow("Expression", "${o.optString("exprName")} (#${o.optInt("expr") + 1})")
                                InfoRow("Notifications shown", o.optInt("notifs").toString())
                            }
                        }
                    }
                }

                DevPanel.Link -> {
                    item { LinkPanel() }
                    item { RawConsole { json -> confirm = "Send this command to IRIS?\n\n$json" to { if (!Iris.devRaw(json)) Iris.say("Not a JSON command with \"cmd\"") } } }
                    item { TrafficPanel() }
                }

                DevPanel.Expressions -> {
                    val c = cat
                    if (c == null) item { Text("Loading...", color = th.dim) }
                    else {
                        item { Text("Show any expression from any theme - including the status ones.", color = th.dim, fontSize = 13.sp) }
                        c.themeNames.forEachIndexed { ti, tn ->
                            item(key = "th$ti") {
                                IrisCard {
                                    Text("${eyeThemeEmoji(ti)}  $tn", fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        c.names.forEachIndexed { i, n ->
                                            if (c.themes.getOrNull(i) == ti) {
                                                Chip(n, selected = o?.optInt("expr", -1) == i) { Iris.devShowExpression(i) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                DevPanel.Sensors -> {
                    if (o == null) item { Text("Loading...", color = th.dim) }
                    else {
                        item {
                            IrisCard {
                                Text("Accelerometer (QMI8658)", fontWeight = FontWeight.Bold)
                                if (!o.optBoolean("imuOk")) Text("Not detected (SDA 6 / SCL 7)", color = th.bad)
                                else {
                                    Axis("X", o.optDouble("ax"))
                                    Axis("Y", o.optDouble("ay"))
                                    Axis("Z", o.optDouble("az"))
                                    InfoRow("|a|", String.format("%.2f g (about 1.00 when still)", o.optDouble("g")))
                                    InfoRow("Shakes detected", o.optInt("shakes").toString())
                                    InfoRow("Jolts counted", o.optInt("peaks").toString() + "  (3 quick jolts = 1 shake)")
                                    InfoRow("Rotation", "%.0f °/s".format(o.optDouble("gyro", 0.0)))
                                    InfoRow("Data format", o.optString("imuOrder", "-"))
                                    if (o.has("flicks")) {
                                        InfoRow("Menu tilt (lateral)", "%+.2f g".format(o.optDouble("lat", 0.0)))
                                        InfoRow("Menu flicks", o.optInt("flicks").toString() + "  (only while the menu is open)")
                                    }
                                }
                            }
                        }
                        item {
                            IrisCard {
                                Text("Battery (GPIO1)", fontWeight = FontWeight.Bold)
                                InfoRow("Voltage", String.format("%.2f V", o.optDouble("batV")))
                                InfoRow("Level", "${o.optInt("bat")}%")
                                InfoRow("State (estimated)", o.optString("batState"))
                            }
                        }
                    }
                }

                DevPanel.Firmware -> {
                    item {
                        IrisCard {
                            Text("Upload firmware over Bluetooth", fontWeight = FontWeight.Bold)
                            Text(
                                "Arduino IDE: Sketch → Export Compiled Binary, copy ESP32S3_Cute_Eyes.ino.bin to the phone and pick it here. " +
                                    "Use the plain .ino.bin. Takes 2-5 minutes: keep the phone close and its screen on.",
                                color = th.dim, fontSize = 13.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            val p = fw
                            if (p != null) {
                                LinearProgressIndicator(progress = { p }, color = th.accent, trackColor = th.card2, modifier = Modifier.fillMaxWidth())
                                Text("${(p * 100).toInt()}%  - don't close the app", color = th.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            } else {
                                PrimaryButton("📦  Choose .bin file") {
                                    DevGate.allowLeave = true
                                    pickFirmware.launch(arrayOf("application/octet-stream", "*/*"))
                                }
                            }
                        }
                    }
                    item {
                        IrisCard {
                            Text("Releases on GitHub", fontWeight = FontWeight.Bold)
                            InfoRow("Repo", Updater.repo.ifEmpty { "(not set in this build)" })
                            InfoRow("Latest IRIS", Updater.fwLatest.value?.version ?: "-")
                            InfoRow("Latest app", Updater.appLatest.value?.name ?: "-")
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SoftButton("🔄  Check", Modifier.weight(1f)) { Updater.checkNow() }
                                SoftButton("Reboot", Modifier.weight(1f), danger = true) {
                                    confirm = "Reboot IRIS now?" to {
                                        DevGate.log("Reboot")
                                        Iris.devReboot()
                                    }
                                }
                            }
                        }
                    }
                }

                DevPanel.Logs -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SoftButton("Clear", Modifier.weight(1f)) { Iris.devClearLog() }
                            SoftButton("Share", Modifier.weight(1f)) { share(ctx, "IRIS log", logs.joinToString("\n")) }
                        }
                    }
                    item { Terminal(logs.takeLast(200), "Waiting for log lines...") }
                }

                DevPanel.Report -> {
                    item {
                        val report = buildReport(ctx, o)
                        IrisCard {
                            Text("Diagnostics report", fontWeight = FontWeight.Bold)
                            Text("Everything useful for troubleshooting in one text: versions, device state, settings, link, permissions, printers and the latest log. Passwords and access codes are left out.", color = th.dim, fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            PrimaryButton("📤  Share report") {
                                DevGate.log("Shared a diagnostics report")
                                share(ctx, "IRIS diagnostics", report)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Terminal(report.lines().take(80), "")
                    }
                }

                DevPanel.Security -> {
                    item {
                        IrisCard {
                            Text("Protection", fontWeight = FontWeight.Bold)
                            Text(
                                "• Phone screen lock every visit\n• IRIS developer login (wrong tries lock it for 1, 5, then 30 min)\n" +
                                    "• Locks when idle, when you leave, or when the app goes to the background\n• No screenshots or screen recording here\n" +
                                    "• Change IRIS's developer password in the firmware's Config.h (DEV_USER / DEV_PASS)",
                                color = th.dim, fontSize = 12.sp, lineHeight = 18.sp,
                            )
                            SelectRow("Lock after idle", null, listOf(1 to "1 minute", 3 to "3 minutes", 5 to "5 minutes", 10 to "10 minutes"), autoLock) { DevGate.setAutoLock(it) }
                        }
                    }
                    item {
                        val audit by DevGate.audit.collectAsState()
                        IrisCard {
                            Text("Activity record (this phone)", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Terminal(audit.reversed().take(60), "Nothing yet")
                        }
                    }
                }
            }
        }
    }

    confirm?.let { (q, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = th.card,
            title = { Text("Are you sure?") },
            text = { Text(q) },
            confirmButton = { TextButton(onClick = { confirm = null; action() }) { Text("Yes", color = th.bad, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel", color = th.dim) } },
        )
    }
}

// ====================================================================== panels

@Composable
private fun SelfTest(o: JSONObject?) {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val stage by Iris.stage.collectAsState()
    val statuses by BambuWatcher.statuses.collectAsState()
    val printers by BambuWatcher.printers.collectAsState()
    data class Check(val name: String, val level: Int, val detail: String)   // 0 ok, 1 warn, 2 fail
    val checks = mutableListOf<Check>()
    checks += Check("Bluetooth link", if (stage == Stage.Ready) 0 else 2, stage.name)
    if (o != null) {
        val fwv = o.optString("fw")
        checks += Check("Firmware", if (Updater.newer("2.3.0", fwv)) 1 else 0, "v$fwv")
        checks += Check("Motion sensor", if (o.optBoolean("imuOk")) 0 else 2, if (o.optBoolean("imuOk")) "QMI8658 OK" else "not detected")
        val v = o.optDouble("batV")
        val bs = o.optString("batState")
        checks += Check("Battery reading", if (bs == "none" || v in 3.0..4.35) 0 else 1, "%.2f V, %s".format(v, bs))
        val heap = o.optLong("heap") / 1024
        checks += Check("Free memory", if (heap > 60) 0 else if (heap > 30) 1 else 2, "$heap KB heap, ${o.optLong("psram") / 1024} KB PSRAM")
        val temp = o.optDouble("temp")
        checks += Check("Chip temperature", if (temp < 65) 0 else if (temp < 80) 1 else 2, "%.0f °C".format(temp))
        val wifi = o.optString("wifi")
        checks += Check("Wi-Fi", if (wifi == "connected" || wifi == "off") 0 else 1, wifi + (o.optString("ssid").takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""))
        checks += Check("Time zone", if (o.optString("tz").isNotEmpty()) 0 else 1, o.optString("tz").ifEmpty { "not set" })
    }
    checks += Check("Notification access", if (IrisNotificationListener.isEnabled(ctx)) 0 else 1, if (IrisNotificationListener.isEnabled(ctx)) "on" else "off")
    if (printers.isNotEmpty()) {
        val online = statuses.values.count { it.online }
        checks += Check("Printers", if (online == printers.size) 0 else 1, "$online of ${printers.size} online")
    }
    IrisCard {
        val bad = checks.count { it.level == 2 }
        val warn = checks.count { it.level == 1 }
        Text(if (bad == 0 && warn == 0) "✅  Everything looks healthy" else "Self-test: $bad problem(s), $warn warning(s)", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        checks.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (c.level == 0) "🟢" else if (c.level == 1) "🟡" else "🔴", fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
                Text(c.name, modifier = Modifier.weight(1f), fontSize = 14.sp)
                Text(c.detail, color = th.dim, fontSize = 12.sp, textAlign = TextAlign.End)
            }
        }
    }
}

/** A small line chart with the current value. */
@Composable
private fun Spark(name: String, data: List<Float>?, unit: String, color: Color) {
    val th = LocalAppTheme.current
    val pts = data?.toList().orEmpty()
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row {
            Text(name, color = th.dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(pts.lastOrNull()?.let { "%.2f".format(it).trimEnd('0').trimEnd('.') + " " + unit } ?: "-", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            if (pts.size < 2) return@Canvas
            val lo = pts.min()
            val hi = pts.max()
            val span = (hi - lo).takeIf { it > 1e-6f } ?: 1f
            val path = Path()
            pts.forEachIndexed { i, v ->
                val x = size.width * i / (pts.size - 1)
                val y = size.height - (v - lo) / span * size.height * 0.9f - size.height * 0.05f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(2.dp.toPx()))
            drawCircle(color, 3.dp.toPx(), Offset(size.width, size.height - (pts.last() - lo) / span * size.height * 0.9f - size.height * 0.05f))
        }
    }
}

@Composable
private fun LinkPanel() {
    val stage by Iris.stage.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    IrisCard {
        Text("Bluetooth link", fontWeight = FontWeight.Bold)
        InfoRow("State", stage.name)
        InfoRow("Device", Iris.ble.deviceName.ifEmpty { "-" })
        InfoRow("Packet size", "${Iris.ble.chunkSize} bytes")
        InfoRow("Firmware uploads", if (Iris.ble.supportsFirmwareUpload) "supported" else "not supported")
        InfoRow("Messages sent / received", "${Iris.msgsOut} / ${Iris.msgsIn}")
        InfoRow("Reconnect attempts", Iris.reconnects.toString())
        InfoRow("Last drop", if (Iris.lastDisconnect == 0L) "none" else "${(now - Iris.lastDisconnect) / 1000} s ago")
    }
}

@Composable
private fun RawConsole(onSend: (String) -> Unit) {
    val th = LocalAppTheme.current
    var text by remember { mutableStateOf("{\"cmd\":\"status\"}") }
    IrisCard {
        Text("Command console", fontWeight = FontWeight.Bold)
        Text("Send any JSON command to IRIS. Answers show up in the traffic below.", color = th.dim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            text, { text = it }, singleLine = false, minLines = 2,
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = th.text),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = th.accent, unfocusedBorderColor = th.dim.copy(alpha = 0.5f), cursorColor = th.accent),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("status", "dev_status", "info", "get_settings").forEach { c -> Chip(c) { text = "{\"cmd\":\"$c\"}" } }
        }
        Spacer(Modifier.height(8.dp))
        SoftButton("Send", Modifier.fillMaxWidth()) { onSend(text.trim()) }
    }
}

@Composable
private fun TrafficPanel() {
    val traffic by Iris.traffic.collectAsState()
    var paused by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<List<String>>(emptyList()) }
    IrisCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Traffic (→ to IRIS, ← from IRIS)", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Chip(if (paused) "▶ Resume" else "⏸ Pause", selected = paused) {
                if (!paused) frozen = traffic
                paused = !paused
            }
        }
        Spacer(Modifier.height(8.dp))
        Terminal((if (paused) frozen else traffic).reversed().take(80), "Nothing yet")
    }
}

@Composable
private fun Terminal(lines: List<String>, empty: String) {
    val th = LocalAppTheme.current
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(th.radius.coerceAtMost(14.dp)))
            .background(Color.Black)
            .padding(10.dp)
            .horizontalScroll(rememberScrollState()),
    ) {
        if (lines.isEmpty()) Text(empty, color = th.dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        lines.forEach { Text(it, color = Color(0xFFB8F5C8), fontSize = 11.sp, fontFamily = FontFamily.Monospace, softWrap = false) }
    }
}

@Composable
private fun Axis(name: String, v: Double) {
    val th = LocalAppTheme.current
    val c = v.coerceIn(-2.0, 2.0)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
        LinearProgressIndicator(
            progress = { ((c + 2.0) / 4.0).toFloat() },
            color = th.accent, trackColor = th.card2,
            modifier = Modifier.weight(1f),
        )
        Text(String.format("%6.2f g", v), color = th.dim, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp))
    }
}

private fun uptime(s: Long): String {
    val d = s / 86400
    val h = s % 86400 / 3600
    val m = s % 3600 / 60
    return (if (d > 0) "${d}d " else "") + (if (h > 0) "${h}h " else "") + "${m}m ${s % 60}s"
}

private fun share(ctx: android.content.Context, title: String, text: String) {
    DevGate.allowLeave = true
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(i, title))
}

private fun buildReport(ctx: android.content.Context, d: JSONObject?): String {
    val sb = StringBuilder()
    sb.appendLine("IRIS diagnostics - " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()))
    sb.appendLine("App v${Updater.appVersion} (${Updater.appCode}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
    sb.appendLine("Link: ${Iris.stage.value} · packet ${Iris.ble.chunkSize} B · sent ${Iris.msgsOut} · received ${Iris.msgsIn} · reconnects ${Iris.reconnects}")
    sb.appendLine("Updates: repo=${Updater.repo.ifEmpty { "-" }} latest IRIS=${Updater.fwLatest.value?.version ?: "-"} latest app=${Updater.appLatest.value?.name ?: "-"}")
    val (g, n) = permissionSummary(ctx)
    sb.appendLine("Permissions: $g of $n allowed · notification access ${IrisNotificationListener.isEnabled(ctx)}")
    sb.appendLine()
    sb.appendLine("Device status: " + (d?.let { o -> JSONObject(o.toString()).apply { remove("mac") }.toString(2) } ?: "-"))
    sb.appendLine()
    sb.appendLine("Settings: " + (Iris.settings.value?.toString() ?: "-"))
    sb.appendLine()
    sb.appendLine("Printers:")
    BambuWatcher.printers.value.forEachIndexed { i, p ->
        val s = BambuWatcher.statuses.value[i]
        sb.appendLine("  ${p.name} @ ${p.ip}: " + (s?.let { if (it.online) "${it.state} ${it.pct}%" else "offline (${it.problem})" } ?: "-"))
    }
    sb.appendLine()
    sb.appendLine("Last log lines:")
    Iris.logs.value.takeLast(60).forEach { sb.appendLine("  $it") }
    return sb.toString()
}
