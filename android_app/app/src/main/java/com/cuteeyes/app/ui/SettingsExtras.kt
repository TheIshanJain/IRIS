package com.cuteeyes.app.ui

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuteeyes.app.DeviceSettings
import com.cuteeyes.app.Iris
import com.cuteeyes.app.Stage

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
                "⚠️  Caution: the always-on display keeps the screen lit all the time, so the battery drains much faster. Deep sleep is paused while it's on.",
                color = th.warn, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
        if (on) {
            Spacer(Modifier.height(6.dp))
            SelectRow(
                "Show", null,
                listOf(0 to "One expression", 1 to "Auto-change", 2 to "Clock", 3 to "My photo"),
                cur?.aodMode ?: 0,
            ) { mode ->
                if (mode == 3 && cur?.hasPhoto != true) Iris.say("Add a photo first (My photo, below)")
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
        Text("The centre of your photo is used. It takes about 10 seconds to send.", color = th.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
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

// ================================================================ POWER & SLEEP

@Composable
fun PowerCard(cur: DeviceSettings?) {
    val th = LocalAppTheme.current
    val stage by Iris.stage.collectAsState()
    val waking by Iris.waking.collectAsState()
    val asleep = stage == Stage.Asleep
    IrisCard(highlighted = asleep) {
        if (asleep) {
            Text("😴  IRIS is asleep", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
                "It listens for your phone for a moment every ~20 seconds. Waking can take up to half a minute - keep the phone close.",
                color = th.dim, fontSize = 12.sp, lineHeight = 16.sp,
            )
            Spacer(Modifier.height(10.dp))
            PrimaryButton(if (waking) "⏳  Waking IRIS..." else "☀️  Wake IRIS", Modifier.fillMaxWidth(), enabled = !waking) { Iris.wake() }
            Text("You can also press IRIS's BOOT button.", color = th.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        } else {
            SelectRow(
                "Deep sleep after", "with no notifications, connections or shakes",
                listOf(60 to "1 hour", 180 to "3 hours", 360 to "6 hours", 720 to "12 hours", 0 to "Never"),
                cur?.sleepAfter ?: 180,
            ) { Iris.set("sleepAfter", it) }
            Text(
                "Before sleeping IRIS says so on screen. While asleep it uses very little battery and wakes from here (\"Wake IRIS\") or its BOOT button. Not used while the always-on display is on.",
                color = th.dim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 6.dp),
            )
            SoftButton("😴  Sleep now", Modifier.fillMaxWidth(), enabled = stage == Stage.Ready) { Iris.sleepNow() }
        }
    }
}

/** Shown at the top of the tabs while IRIS sleeps. */
@Composable
fun AsleepBanner() {
    val th = LocalAppTheme.current
    val waking by Iris.waking.collectAsState()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(th.accent.copy(alpha = 0.22f), th.accent2.copy(alpha = 0.22f))))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("😴", fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("IRIS is asleep", fontWeight = FontWeight.Bold)
            Text(if (waking) "Waking it up..." else "Saving battery. Showing the last known info.", color = th.dim, fontSize = 12.sp)
        }
        if (!waking) SoftButton("Wake", Modifier.width(90.dp)) { Iris.wake() }
    }
}
