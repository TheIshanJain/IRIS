package com.cuteeyes.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.cuteeyes.app.BambuConfig
import com.cuteeyes.app.BambuStatus
import com.cuteeyes.app.BambuWatcher
import com.cuteeyes.app.DeviceSettings
import com.cuteeyes.app.GifMaker
import com.cuteeyes.app.Iris
import com.cuteeyes.app.Stage
import kotlinx.coroutines.delay

// ================================================================ GREETING (moved here from Eyes)

@Composable
fun GreetingCard() {
    val th = LocalAppTheme.current
    val set by Iris.settings.collectAsState()
    val info by Iris.info.collectAsState()
    var nameField by remember { mutableStateOf<String?>(null) }
    val name = nameField ?: set?.name.orEmpty()
IrisCard {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(th.radius, th.radius, th.radius, 6.dp))
            .background(Brush.linearGradient(listOf(th.accent.copy(alpha = 0.18f), th.accent2.copy(alpha = 0.18f))))
            .padding(16.dp),
    ) {
        Text(
            buildAnnotatedString {
                append(info?.greet ?: "Hello")
                if (name.isNotEmpty()) {
                    append(", ")
                    withStyle(SpanStyle(color = th.accent2)) { append(name) }
                }
                append("! 👋")
            },
            style = MaterialTheme.typography.titleLarge,
        )
    }
    Spacer(Modifier.height(12.dp))
    Text("Your name", fontWeight = FontWeight.SemiBold)
    Text("IRIS greets you by name every time it wakes up. English letters only.", color = th.dim, fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = name,
        onValueChange = { nameField = it.take(16) },
        singleLine = true,
        placeholder = { Text("Your name", color = th.dim) },
        shape = RoundedCornerShape(th.radius.coerceAtMost(16.dp)),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = th.accent, unfocusedBorderColor = th.dim.copy(alpha = 0.5f), cursorColor = th.accent),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PrimaryButton("Save", Modifier.weight(1f)) {
            Iris.set("name", name.trim())
            nameField = null
            Iris.say("Saved")
        }
        SoftButton("👋 Say hello", Modifier.weight(1f)) { Iris.greet() }
    }
    info?.let {
        Spacer(Modifier.height(8.dp))
        Text(
            if (it.haveLoc) "Greeting picked for ${it.location}" else "Location unknown yet - IRIS says Hello",
            color = th.dim,
            fontSize = 12.sp,
        )
    }
}
}

// ================================================================ CLOCK STYLE

private data class ClockStyleInfo(val id: Int, val emoji: String, val name: String, val about: String)

private val CLOCK_STYLES = listOf(
    ClockStyleInfo(0, "⏱️", "Classic", "Big digits, seconds ring and the weather"),
    ClockStyleInfo(1, "🕰️", "Analog", "A real watch face with smooth sweeping hands"),
    ClockStyleInfo(2, "🪐", "Orbit", "Hour planets, a minute ring and a seconds comet"),
    ClockStyleInfo(3, "🔤", "Words", "Says the time: \"IT'S QUARTER PAST TEN\""),
    ClockStyleInfo(4, "👀", "Eye Clock", "Two eyes look at the hour and the minute"),
    ClockStyleInfo(5, "🖼️", "My photo", "Your photo with a little time badge"),
    ClockStyleInfo(6, "🔢", "LED Segments", "Glowing 7-segment digits, like a bench clock"),
    ClockStyleInfo(7, "💡", "Binary", "Hours, minutes and seconds as rows of LEDs"),
    ClockStyleInfo(8, "⭕", "Rings", "Three arcs fill up: hours, minutes, seconds"),
    ClockStyleInfo(9, "📈", "Oscilloscope", "A scope trace with the time as the readout"),
    ClockStyleInfo(10, "👾", "Retro Pixel", "Chunky 8-bit digits with scanlines"),
    ClockStyleInfo(11, "🎞️", "My GIF", "Your GIF playing, with a little time badge"),
)

@Composable
fun ClockStyleCard(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val selected = cur?.clockStyle ?: 0
    IrisCard {
        Text("Clock style", fontWeight = FontWeight.SemiBold)
        Text("Shown when IRIS is left alone (and in the always-on display).", color = th.dim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        CLOCK_STYLES.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                pair.forEach { st ->
                    val on = st.id == selected
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(th.radius.coerceAtMost(18.dp)))
                            .background(if (on) th.accent.copy(alpha = 0.16f) else th.card2)
                            .border(if (on) 2.dp else 0.dp, if (on) th.accent else th.card2, RoundedCornerShape(th.radius.coerceAtMost(18.dp)))
                            .clickable {
                                if (st.id == 5 && cur?.hasPhoto != true) Iris.say("Add a photo first (My photo, below)")
                                else if (st.id == 11 && cur?.hasGif != true) Iris.say("Add a GIF first (My GIF, below)")
                                else Iris.set("clockStyle", st.id)
                            }
                            .padding(12.dp),
                    ) {
                        Text(st.emoji, fontSize = 24.sp)
                        Text(st.name, fontWeight = FontWeight.Bold, color = if (on) th.accent else th.text)
                        Text(st.about, color = th.dim, fontSize = 11.sp, lineHeight = 14.sp)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ================================================================ ALWAYS-ON DISPLAY

@Composable
fun AlwaysOnCard(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val themes by Iris.themes.collectAsState()
    val on = cur?.aodOn ?: false
    IrisCard(highlighted = on) {
        ToggleRow("Always-on display", "IRIS's screen never switches off", "🌙", on) { Iris.set("aodOn", it) }
        Box(
            Modifier.fillMaxWidth().padding(top = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(th.warn.copy(alpha = 0.14f))
                .padding(10.dp),
        ) {
            Text(
                "⚠️  Caution: the always-on display keeps the screen lit all the time, so the battery drains much faster. It pauses by itself in battery saver.",
                color = th.warn, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
        if (on) {
            Spacer(Modifier.height(6.dp))
            SelectRow(
                "Show", null,
                listOf(0 to "One expression", 1 to "Auto-change", 2 to "Clock", 3 to "My photo", 4 to "My GIF"),
                cur?.aodMode ?: 0,
            ) { mode ->
                if (mode == 3 && cur?.hasPhoto != true) Iris.say("Add a photo first (My photo, below)")
                else if (mode == 4 && cur?.hasGif != true) Iris.say("Add a GIF first (My GIF, below)")
                else Iris.set("aodMode", mode)
            }
            when (cur?.aodMode ?: 0) {
                0 -> {
                    // any expression from the eye styles the user can pick
                    val names = themes.flatMap { it.expressions }.distinct()
                    if (names.isNotEmpty()) {
                        SelectRow("Expression", "Stays on screen all the time", names.map { it to it }, cur?.aodExpr ?: names.first()) {
                            Iris.set("aodExpr", it)
                        }
                    }
                }
                1 -> SelectRow(
                    "Change every", "Cycles through your eye style",
                    listOf(10 to "10 seconds", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes", 900 to "15 minutes"),
                    cur?.aodEvery ?: 30,
                ) { Iris.set("aodEvery", it) }
                2 -> Text("Uses your clock style (above).", color = th.dim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                else -> {}
            }
            ToggleRow("Dim while always-on", "Saves some battery", "🔅", cur?.aodDim ?: true) { Iris.set("aodDim", it) }
        }
    }
}

// ================================================================ MY PHOTO

@Composable
fun PhotoCard(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val preview by Iris.photoPreview.collectAsState()
    val progress by Iris.photoProgress.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) Iris.uploadPhoto(uri)
    }
    IrisCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhotoBubble(if (cur?.hasPhoto == true) preview else null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("My photo", fontWeight = FontWeight.SemiBold)
                Text(
                    if (cur?.hasPhoto == true) "On IRIS. Use it as a clock style or in the always-on display."
                    else "Put your own picture on IRIS's round screen.",
                    color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }
        }
        progress?.let {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { it }, color = th.accent, trackColor = th.card2, modifier = Modifier.fillMaxWidth())
            Text("Sending photo... ${(it * 100).toInt()}%", color = th.dim, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(if (cur?.hasPhoto == true) "🖼️  Change photo" else "🖼️  Choose photo", Modifier.weight(1f), enabled = progress == null) {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if (cur?.hasPhoto == true) SoftButton("Remove", Modifier.weight(0.6f), danger = true, enabled = progress == null) { Iris.deletePhoto() }
        }
        Text("The centre of your photo is used. It takes about 15-30 seconds to send.", color = th.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))

        // ---------------- My GIF (2.3): same section as the photo
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(th.card2))
        Spacer(Modifier.height(14.dp))
        GifSection(cur)
    }
}

@Composable
private fun GifSection(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val busy by Iris.gifBusy.collectAsState()
    val prepared by Iris.gifPrepared.collectAsState()
    val onIris by Iris.gifOnIris.collectAsState()
    val progress by Iris.gifProgress.collectAsState()
    val pickGif = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) Iris.prepareGif(uri)
    }
    val has = cur?.hasGif == true
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(th.card2).border(2.dp, th.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val shown = if (has) onIris else null
            if (shown != null) GifPlayer(shown, 64) else Text("🎞️", fontSize = 26.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("My GIF", fontWeight = FontWeight.SemiBold)
            Text(
                if (has) "On IRIS. Use it as a clock style, in the always-on display, or open it from the BOOT menu."
                else "Put an animated GIF on IRIS. You'll see a preview before it's sent.",
                color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
    if (busy) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(color = th.accent, trackColor = th.card2, modifier = Modifier.fillMaxWidth())
        Text("Getting the GIF ready...", color = th.dim, fontSize = 12.sp)
    }
    prepared?.let { r ->
        // the preview: exactly the frames and colours IRIS will show, on a round screen
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Preview on IRIS", color = th.dim, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.size(200.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black)
                    .border(4.dp, th.card2, CircleShape),
                contentAlignment = Alignment.Center,
            ) { GifPlayer(r, 200) }
            Spacer(Modifier.height(6.dp))
            val kb = r.file.size / 1024
            Text(
                "${r.frames.size} frames · ${if (kb >= 1024) "%.1f MB".format(kb / 1024f) else "$kb KB"} · about ${r.seconds} s to send",
                color = th.dim, fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("📤  Send to IRIS", Modifier.weight(1f), enabled = progress == null) { Iris.sendPreparedGif() }
            SoftButton("Cancel", Modifier.weight(0.6f), enabled = progress == null) { Iris.gifPrepared.value = null }
        }
    }
    progress?.let {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(progress = { it }, color = th.accent, trackColor = th.card2, modifier = Modifier.fillMaxWidth())
        Text("Sending GIF... ${(it * 100).toInt()}%", color = th.dim, fontSize = 12.sp)
    }
    if (prepared == null) {
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(if (has) "🎞️  Change GIF" else "🎞️  Choose GIF", Modifier.weight(1f), enabled = progress == null && !busy) {
                pickGif.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.SingleMimeType("image/gif")))
            }
            if (has) SoftButton("Remove", Modifier.weight(0.6f), danger = true, enabled = progress == null) { Iris.deleteGif() }
        }
    }
    Text(
        "The centre is used. Up to 150 frames (~10 s); longer GIFs are trimmed to fit. Needs IRIS 2.3.",
        color = th.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
    )
}

/** Plays a converted GIF using IRIS's own colours. Two bitmaps take turns so Compose redraws each frame. */
@Composable
private fun GifPlayer(r: GifMaker.Result, sizeDp: Int) {
    val bufs = remember(r) {
        Array(2) { Bitmap.createBitmap(GifMaker.SIZE, GifMaker.SIZE, Bitmap.Config.ARGB_8888) }
    }
    val px = remember(r) { IntArray(GifMaker.SIZE * GifMaker.SIZE) }
    var shown by remember(r) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(r) {
        var f = 0
        var which = 0
        while (true) {
            val idx = r.frames[f]
            for (i in px.indices) px[i] = r.palette[idx[i].toInt() and 0xFF]
            val b = bufs[which]
            b.setPixels(px, 0, GifMaker.SIZE, 0, 0, GifMaker.SIZE, GifMaker.SIZE)
            shown = b
            which = 1 - which
            delay(r.delays[f].toLong().coerceAtLeast(20))
            f = (f + 1) % r.frames.size
        }
    }
    shown?.let {
        Image(it.asImageBitmap(), contentDescription = "GIF preview", contentScale = ContentScale.Crop, modifier = Modifier.size(sizeDp.dp))
    }
}

// ================================================================ BOOT MENU, MUSIC (2.3)

@Composable
fun MenuCard(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    IrisCard {
        Text("🎛️  IRIS's menu", fontWeight = FontWeight.SemiBold)
        Text(
            "Press BOOT once to open it: Focus timer, Clock, Relax mode (and My GIF / photo).\n" +
                "• Tilt-flick IRIS right or left to move\n• Press BOOT once to choose\n• Press BOOT twice quickly to go back / close",
            color = th.dim, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(4.dp))
        SelectRow(
            "Flick direction", "If moving feels backwards or needs a tilt the other way, try the next option",
            listOf(0 to "Normal", 1 to "Reversed", 2 to "Other axis", 3 to "Other axis, reversed"),
            cur?.navDir ?: 0,
        ) { Iris.set("navDir", it) }
    }
}

@Composable
fun MusicCard() {
    val th = LocalAppTheme.current
    val ctx = LocalContext.current
    val beat by Iris.beatSync.collectAsState()
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Iris.setBeatSync(granted)
        if (!granted) Iris.say("Without it IRIS still grooves, just not in time with the song")
    }
    IrisCard {
        Text("🎧  Music", fontWeight = FontWeight.SemiBold)
        Text(
            "When Spotify, YouTube Music or any player is playing, IRIS puts on headphones that match its eye style and bobs along. No song names are shown.",
            color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
        )
        ToggleRow("Dance to the beat", "Listens to the song's bass so IRIS nods in time. Android needs the microphone permission for this; nothing is recorded.", "🥁", beat) { on ->
            if (!on) Iris.setBeatSync(false)
            else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) Iris.setBeatSync(true)
            else askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@Composable
private fun PhotoBubble(bmp: Bitmap?) {
    val th = LocalAppTheme.current
    Box(
        Modifier.size(64.dp).clip(CircleShape).background(th.card2).border(2.dp, th.accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), contentDescription = "Photo on IRIS", contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp))
        } else {
            Text("📷", fontSize = 26.sp)
        }
    }
}

// ================================================================ POWER & BATTERY

/** IRIS's own Wi-Fi switch (also on the Wi-Fi tab). */
@Composable
fun IrisWifiToggle(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val status by Iris.status.collectAsState()
    val on = cur?.wifiOn ?: true
    ToggleRow(
        "IRIS Wi-Fi",
        if (on) "On: IRIS gets the time, weather and updates itself"
        else "Off: saves battery. Your phone sends the time and weather instead",
        "📶", on,
    ) { Iris.set("wifiOn", it) }
    if (on && status?.saver == true) {
        Text(
            "Paused by battery saver until IRIS is charging.",
            color = th.dim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
fun PowerCard(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val status by Iris.status.collectAsState()
    val saver = status?.saver == true
    IrisCard(highlighted = saver) {
        IrisWifiToggle(cur)
        Spacer(Modifier.height(8.dp))
        if (saver) {
            Text("🪫  Battery saver is on" + (status?.battery?.takeIf { it >= 0 }?.let { " ($it%)" } ?: ""),
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Dimmer screen, screen off after 30 seconds, Wi-Fi off and the always-on display paused. " +
                    "It switches back by itself once IRIS is charging.",
                color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
            )
        } else {
            Text("🔋  Battery saver", fontWeight = FontWeight.SemiBold)
            Text(
                "Turns on by itself below 20% battery: you get a notification on this phone and on IRIS, " +
                    "then the screen dims, turns off after 30 seconds, Wi-Fi goes off and the always-on display pauses. " +
                    "Off again once IRIS is charging.",
                color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
        Text(
            "To save more: the screen turns off after the screen timeout and only comes back for a shake, " +
                "a notification, the app, the BOOT button or a battery alert.",
            color = th.dim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(6.dp))
        SelectRow(
            "Battery ring", "A glowing ring round IRIS's screen: its length and colour show the battery",
            listOf(1 to "Always", 2 to "When the screen wakes", 0 to "Off"),
            cur?.battRing ?: 1,
        ) { Iris.set("battRing", it) }
        Spacer(Modifier.height(10.dp))
        PowerButtons()
    }
}

@Composable
private fun PowerButtons() {
    val th = LocalAppTheme.current
    val off by Iris.irisOff.collectAsState()
    val stage by Iris.stage.collectAsState()
    var ask by remember { mutableStateOf<String?>(null) }
    Text("⏻  Switch IRIS on and off", fontWeight = FontWeight.SemiBold)
    Text(
        if (off && stage != Stage.Ready) "IRIS is switched off. Hold its BOOT button for about 2 seconds to switch it on."
        else "On IRIS: hold BOOT for about 2 seconds for Restart / Power off / Factory reset. " +
            "When it's off, hold BOOT again to switch it on.",
        color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
    )
    if (stage == Stage.Ready) {
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("Restart", Modifier.weight(1f)) { ask = "restart" }
            SoftButton("Power off", Modifier.weight(1f)) { ask = "off" }
            SoftButton("Reset", Modifier.weight(1f), danger = true) { ask = "reset" }
        }
    }
    ask?.let { what ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = {
                Text(
                    when (what) {
                        "restart" -> "Restart IRIS?"
                        "off" -> "Switch IRIS off?"
                        else -> "Factory reset IRIS?"
                    },
                )
            },
            text = {
                Text(
                    when (what) {
                        "restart" -> "It will be back in a few seconds and reconnect by itself."
                        "off" -> "To switch it back on, hold its BOOT button for about 2 seconds. " +
                            "While off it uses very little battery (but not zero)."
                        else -> "This erases IRIS's settings, saved Wi-Fi, location, pairing, photo and GIF. " +
                            "You'll pair it again with the code on its screen. Can't be undone."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    when (what) {
                        "restart" -> Iris.restartIris()
                        "off" -> Iris.powerOffIris()
                        else -> Iris.factoryResetIris()
                    }
                    ask = null
                }) { Text(if (what == "reset") "Erase" else "Yes", color = if (what == "reset") th.bad else th.accent) }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel", color = th.dim) } },
            containerColor = th.card,
            titleContentColor = th.text,
            textContentColor = th.dim,
        )
    }
}

// ================================================================ BAMBU MONITOR (2.3)

@Composable
fun BambuCard() {
    val th = LocalAppTheme.current
    val list by BambuWatcher.printers.collectAsState()
    val statuses by BambuWatcher.statuses.collectAsState()
    val pictures by BambuWatcher.pictures.collectAsState()
    var editing by remember { mutableStateOf<Int?>(null) }        // -1 = new printer
    IrisCard {
        Text("🖨️  Bambu monitor", fontWeight = FontWeight.SemiBold)
        Text(
            "Your Bambu Lab printers on IRIS: BOOT menu → Bambu monitor. Flick to change printer, press for details. " +
                "This phone watches them on your Wi-Fi (read-only) and IRIS pops up when a print is done or fails.",
            color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
        )
        list.forEachIndexed { i, p ->
            val st = statuses[i]
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(th.card2)
                    .clickable { editing = i }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val pic = pictures[i]
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(th.card), contentAlignment = Alignment.Center) {
                    if (pic != null) Image(pic.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp))
                    else Text("🖨️", fontSize = 20.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontWeight = FontWeight.SemiBold)
                    Text(bambuLine(st), color = if (st?.online == true) th.accent else th.dim, fontSize = 12.sp)
                }
                Text("✏️", fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (list.size < BambuWatcher.MAX) {
            PrimaryButton(if (list.isEmpty()) "➕  Add a printer" else "➕  Add another printer (${list.size}/${BambuWatcher.MAX})") { editing = -1 }
        } else {
            Text("10 printers is the most IRIS can show.", color = th.dim, fontSize = 12.sp)
        }
        Text(
            "On each printer: Settings → WLAN shows its IP address and access code; Settings → Device shows the serial number. " +
                "The phone must be on the same Wi-Fi as the printers. The job's picture may need the printer's " +
                "LAN Only + Developer Mode; without it IRIS shows a little printer instead.",
            color = th.dim, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 8.dp),
        )
    }
    editing?.let { idx ->
        BambuDialog(if (idx >= 0) list.getOrNull(idx) else null, onDelete = if (idx >= 0) ({ BambuWatcher.remove(idx); editing = null }) else null,
            onDismiss = { editing = null }) { cfg ->
            BambuWatcher.put(if (idx >= 0) idx else null, cfg)
            editing = null
        }
    }
}

private fun bambuLine(st: BambuStatus?): String {
    if (st == null) return "Connecting..."
    if (!st.online) return "Offline: " + (st.problem ?: "not reachable")
    fun hm(m: Int) = if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
    return when (st.state) {
        "RUNNING" -> "Printing ${st.pct}%" + (if (st.remain >= 0) " · ${hm(st.remain)} left" else "")
        "PREPARE" -> "Preparing"
        "PAUSE" -> "Paused at ${st.pct}%"
        "FINISH" -> "Finished" + (if (st.job.isNotBlank()) " · ${st.job}" else "")
        "FAILED" -> "Failed" + (if (st.job.isNotBlank()) " · ${st.job}" else "")
        else -> "Idle · bed ${st.bed}°C"
    }
}

@Composable
private fun BambuDialog(start: BambuConfig?, onDelete: (() -> Unit)?, onDismiss: () -> Unit, onSave: (BambuConfig) -> Unit) {
    val th = LocalAppTheme.current
    var name by remember { mutableStateOf(start?.name ?: "") }
    var ip by remember { mutableStateOf(start?.ip ?: "") }
    var serial by remember { mutableStateOf(start?.serial ?: "") }
    var code by remember { mutableStateOf(start?.code ?: "") }
    val ipOk = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(ip.trim())
    val ok = name.isNotBlank() && ipOk && serial.trim().length >= 8 && code.trim().length >= 6
    @Composable
    fun field(label: String, value: String, hint: String, kb: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value, onValueChange = onChange, singleLine = true,
            label = { Text(label) }, placeholder = { Text(hint, color = th.dim) },
            keyboardOptions = KeyboardOptions(keyboardType = kb),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = th.accent, unfocusedBorderColor = th.dim, cursorColor = th.accent,
                focusedTextColor = th.text, unfocusedTextColor = th.text, focusedLabelColor = th.accent, unfocusedLabelColor = th.dim,
            ),
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (start == null) "Add a printer" else "Edit printer") },
        text = {
            Column {
                field("Name on IRIS", name, "Lab X1C") { name = it.take(24) }
                field("IP address", ip, "192.168.1.50", KeyboardType.Uri) { ip = it.trim().take(15) }
                field("Serial number", serial, "01S00C123456789") { serial = it.trim().uppercase().take(20) }
                field("Access code", code, "12345678") { code = it.trim().take(12) }
                Text("The name is what IRIS shows big on its screen.", color = th.dim, fontSize = 11.sp)
                onDelete?.let {
                    Spacer(Modifier.height(8.dp))
                    SoftButton("Remove this printer", danger = true) { it() }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = { onSave(BambuConfig(name.trim(), ip.trim(), serial.trim(), code.trim())) }) {
                Text("Save", color = if (ok) th.accent else th.dim)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = th.dim) } },
        containerColor = th.card,
        titleContentColor = th.text,
        textContentColor = th.text,
    )
}
