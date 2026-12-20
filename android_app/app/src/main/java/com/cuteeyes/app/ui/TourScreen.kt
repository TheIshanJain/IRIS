package com.cuteeyes.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuteeyes.app.Iris
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private enum class Scene { Hello, Ring, Boot, Menu, Shake, Alerts, Music, Focus, Bambu, Power, Clock, Done }

private data class TourStep(
    val emoji: String,
    val title: String,
    val lines: List<String>,
    val scene: Scene,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val part: IrisPart = IrisPart.None,
    val tryLabel: String? = null,
    val tryIt: (() -> Unit)? = null,
    val openPage: String? = null,
)

/**
 * "Learn to use IRIS": a guided tour around a 3D IRIS. Each step turns IRIS to the part that
 * matters, plays what its screen would show, and explains it in a few words.
 */
@Composable
fun TourScreen(onOpen: (String) -> Unit, onClose: () -> Unit) {
    val th = LocalAppTheme.current
    val steps = remember {
        listOf(
            TourStep("👋", "Meet IRIS", listOf("A desk buddy with feelings: its eyes react, blink and look around.", "Drag IRIS to spin it. Tap Next to explore."), Scene.Hello, -0.25f, 0.12f),
            TourStep("🔋", "The battery ring", listOf("The glowing ring round the edge is the battery: longer = fuller.", "Teal → green → yellow → orange → red as it empties.", "A light runs round it while charging; it pulses when low."), Scene.Ring, 0f, 0f, IrisPart.Ring, openPage = "screen"),
            TourStep("🔘", "The BOOT button", listOf("On the right side.", "Press: open the menu.   Press twice: back.", "Hold 2 seconds: Restart, Power off, Factory reset."), Scene.Boot, -0.95f, 0.1f, IrisPart.Boot),
            TourStep("↔️", "Moving through the menu", listOf("Flick IRIS right or left to move.", "Press BOOT once to open, twice to go back.", "Moving the wrong way? Change the flick direction in Motion & menu."), Scene.Menu, 0f, 0.05f, openPage = "motion"),
            TourStep("🫨", "Shake it", listOf("A good shake changes the expression.", "Shaking also wakes the screen and closes pop-ups."), Scene.Shake, -0.15f, 0.1f, openPage = "motion"),
            TourStep("🔔", "Messages and calls", listOf("Notifications from your phone pop up on IRIS.", "Calls show who's calling; it clears when you answer."), Scene.Alerts, 0f, 0f, IrisPart.Screen, "Send a test notification", { Iris.sendTestNotification() }, "notifications"),
            TourStep("🎧", "Music", listOf("Play anything and IRIS puts on headphones and bobs along.", "No song names, no progress bars: just vibes."), Scene.Music, 0.2f, 0.05f, tryLabel = "Put the headphones on", tryIt = { Iris.demoMusic() }, openPage = "music"),
            TourStep("⏱️", "Focus & relax", listOf("Menu → Focus timer: 15, 30, 60 or 120 minutes with breaks.", "Menu → Relax mode: little IRIS solders, probes and builds robots."), Scene.Focus, 0f, 0f),
            TourStep("🖨️", "Bambu monitor", listOf("Your 3D printers on IRIS: name, picture, progress, time left.", "Flick between printers. IRIS pops up when a print finishes."), Scene.Bambu, 0.15f, 0f, tryLabel = "Set up printers", openPage = "bambu"),
            TourStep("⏻", "Off and on", listOf("Hold BOOT 2 s → Power off.", "To switch on, hold BOOT 2 s again. A quick tap won't wake it."), Scene.Power, -0.7f, 0.1f, IrisPart.Boot),
            TourStep("🕰️", "Clocks & always-on", listOf("Leave IRIS alone and a clock appears: 12 styles, even your photo or GIF.", "Always-on keeps something on screen, dimmed."), Scene.Clock, 0f, 0f, tryLabel = "Choose a clock", openPage = "clock"),
            TourStep("🎉", "You're all set", listOf("That's IRIS. Have fun!", "You can come back to this tour any time from Settings."), Scene.Done, -0.3f, 0.15f),
        )
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index]
    val tm = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    val yaw = remember { Animatable(0f) }
    val pitch = remember { Animatable(0f) }
    LaunchedEffect(index) {
        launch { yaw.animateTo(step.yaw, tween(900)) }
        launch { pitch.animateTo(step.pitch, tween(900)) }
    }
    val time by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
    }

    // motion that belongs to a scene, on top of the pose
    val rock = if (step.scene == Scene.Menu) {
        val ph = (time % 1.6f) / 1.6f
        val dir = if (floor(time / 1.6f).toInt() % 2 == 0) 1f else -1f
        if (ph < 0.25f) dir * sin(ph / 0.25f * PI.toFloat()) * 0.35f else 0f
    } else 0f
    val jiggle = if (step.scene == Scene.Shake && (time % 2.2f) < 0.6f) sin(time * 60f) * 14f else 0f
    val float = sin(time * 1.3f) * 0.03f

    Column(Modifier.fillMaxSize().background(th.bg)) {
        // header: progress + close
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                steps.indices.forEach { i ->
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (i <= index) th.accent else th.card2)
                            .clickable { index = i },
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text("✕", color = th.dim, fontSize = 20.sp, modifier = Modifier.clickable { onClose() }.padding(6.dp))
        }

        // IRIS in 3D
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            IrisDevice3D(
                Modifier.fillMaxSize(),
                yaw = yaw.value + rock + float,
                pitch = pitch.value + float * 0.6f,
                shake = jiggle,
                highlight = step.part,
                pulse = 0.5f + 0.5f * sin(time * 4f),
                accent = th.accent,
                onDrag = { dx, dy ->
                    scope.launch {
                        yaw.snapTo((yaw.value - dx * 0.006f).coerceIn(-1.3f, 1.3f))
                        pitch.snapTo((pitch.value + dy * 0.006f).coerceIn(-1.0f, 1.0f))
                    }
                },
            ) { r -> scene(step.scene, r, time, th.accent, tm) }
            if (index == 0) Text("↔  drag to spin", color = th.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
        }

        // explanation
        AnimatedContent(step, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "step") { s ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(th.radius)).background(th.card)
                    .padding(18.dp).verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge(s.emoji, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(s.title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Spacer(Modifier.height(10.dp))
                s.lines.forEach { Text("•  $it", color = th.dim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                if (s.tryLabel != null) {
                    Spacer(Modifier.height(10.dp))
                    SoftButton("✨  ${s.tryLabel}", Modifier.fillMaxWidth()) {
                        s.tryIt?.invoke() ?: s.openPage?.let(onOpen)
                    }
                } else {
                    s.openPage?.let { page ->
                        Text("Settings for this →", color = th.accent, fontSize = 13.sp, modifier = Modifier.clickable { onOpen(page) }.padding(top = 10.dp))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (index > 0) SoftButton("Back", Modifier.weight(0.6f)) { index-- }
            PrimaryButton(if (index == steps.lastIndex) "Done" else "Next", Modifier.weight(1f)) {
                if (index == steps.lastIndex) onClose() else index++
            }
        }
    }
}

// ====================================================================== what the screen shows

private fun DrawScope.text(tm: TextMeasurer, s: String, center: Offset, px: Float, color: Color, bold: Boolean = false) {
    val layout = tm.measure(s, TextStyle(color = color, fontSize = px.toSp(), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}

private fun DrawScope.blinkOpen(t: Float): Float = if ((t % 3.6f) in 3.3f..3.45f) 0.1f else 1f

private fun DrawScope.scene(s: Scene, r: Float, t: Float, accent: Color, tm: TextMeasurer) {
    val c = Offset.Zero
    when (s) {
        Scene.Hello, Scene.Done -> {
            drawEyes(c, r, accent, sin(t * 0.9f) * 0.8f, blinkOpen(t))
            if (s == Scene.Done) for (k in 0 until 6) {
                val a = t * 0.8f + k * PI.toFloat() / 3
                drawCircle(Color(0xFFFFD45A), r * 0.03f, Offset(cos(a) * r * 0.72f, sin(a) * r * 0.72f))
            }
        }
        Scene.Ring -> {
            val pct = (100 - ((t * 12f) % 95f)).toInt()
            val charging = (t % 16f) > 8f
            drawEyes(c, r, accent, 0f, blinkOpen(t))
            drawBatteryRing(c, r, if (charging) 100 - pct else pct, charging, t * 0.6f)
            text(tm, "${if (charging) 100 - pct else pct}%", Offset(0f, r * 0.58f), r * 0.11f, Color.White.copy(alpha = 0.7f))
        }
        Scene.Boot -> {
            val ph = (t % 6f)
            when {
                ph < 2f -> {
                    drawEyes(c, r, accent, 0f, blinkOpen(t))
                    text(tm, "press", Offset(0f, r * 0.6f), r * 0.11f, Color.White.copy(alpha = 0.6f))
                }
                ph < 4f -> menuCard(tm, r, accent, "Focus timer", 0f)
                else -> {
                    powerIcon(r * 0.32f, Color(0xFFFF9A3C))
                    text(tm, "Power off", Offset(0f, r * 0.5f), r * 0.13f, Color.White, true)
                    text(tm, "hold 2 s", Offset(0f, r * 0.7f), r * 0.1f, Color.White.copy(alpha = 0.6f))
                }
            }
        }
        Scene.Menu -> {
            val items = listOf("Focus timer", "Clock", "Relax mode", "Bambu monitor")
            val i = floor(t / 1.6f).toInt()
            val ph = (t % 1.6f) / 1.6f
            val slide = if (ph < 0.25f) (1f - ph / 0.25f) * (if (i % 2 == 0) 1f else -1f) else 0f
            menuCard(tm, r, accent, items[((i % items.size) + items.size) % items.size], slide * r * 0.5f)
            text(tm, "‹  flick  ›", Offset(0f, r * 0.72f), r * 0.09f, Color.White.copy(alpha = 0.5f))
        }
        Scene.Shake -> {
            val which = floor(t / 2.2f).toInt() % 3
            when (which) {
                0 -> drawEyes(c, r, accent, 0f, blinkOpen(t))
                1 -> listOf(-1, 1).forEach { sd ->                          // happy arcs
                    drawArc(Color(0xFFFFC94A), 200f, 140f, false, Offset(sd * r * 0.36f - r * 0.18f, -r * 0.12f), Size(r * 0.36f, r * 0.3f), style = Stroke(r * 0.08f, cap = StrokeCap.Round))
                }
                else -> listOf(-1, 1).forEach { sd -> heart(Offset(sd * r * 0.36f, 0f), r * 0.2f, Color(0xFFFF5A8C)) }
            }
        }
        Scene.Alerts -> {
            if ((t % 8f) < 4f) {
                drawRoundRect(Color(0xFF1E2230), Offset(-r * 0.7f, -r * 0.32f), Size(r * 1.4f, r * 0.64f), CornerRadius(r * 0.12f, r * 0.12f))
                drawCircle(Color(0xFF3DDC84), r * 0.12f, Offset(-r * 0.46f, -r * 0.06f))
                text(tm, "Mom", Offset(r * 0.08f, -r * 0.12f), r * 0.12f, Color.White, true)
                text(tm, "Dinner at 8?", Offset(r * 0.1f, r * 0.08f), r * 0.09f, Color.White.copy(alpha = 0.7f))
            } else {
                for (k in 0 until 3) {
                    val f = ((t * 0.8f) + k / 3f) % 1f
                    drawCircle(Color(0xFF3DDC84).copy(alpha = 1f - f), r * (0.2f + f * 0.4f), Offset(0f, -r * 0.18f), style = Stroke(r * 0.03f))
                }
                drawCircle(Color(0xFF3DDC84), r * 0.16f, Offset(0f, -r * 0.18f))
                text(tm, "Incoming call", Offset(0f, r * 0.28f), r * 0.11f, Color.White, true)
                text(tm, "Aarav", Offset(0f, r * 0.5f), r * 0.1f, Color.White.copy(alpha = 0.7f))
            }
        }
        Scene.Music -> {
            val bob = abs(sin(t * 3.6f)) * r * 0.06f
            val e = Offset(sin(t * 1.8f) * r * 0.05f, -bob)
            drawEyes(e, r, accent, 0f, 1f)
            headphones(e, r * 0.9f, Color(0xFF46E1FF))
            val ny = -r * 0.5f - (t * r * 0.2f) % (r * 0.3f)
            text(tm, "♪", Offset(r * 0.55f, ny), r * 0.16f, Color(0xFFFFD45A))
        }
        Scene.Focus -> {
            val left = 1f - ((t * 0.05f) % 1f)
            drawArc(Color(0xFF2A2D36), 0f, 360f, false, Offset(-r * 0.86f, -r * 0.86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * 0.07f))
            drawArc(Color(0xFFFF9A3C), -90f, left * 360f, false, Offset(-r * 0.86f, -r * 0.86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
            val secs = (left * 25 * 60).toInt()
            text(tm, "%02d:%02d".format(secs / 60, secs % 60), Offset(0f, -r * 0.05f), r * 0.26f, Color.White, true)
            text(tm, "Focus", Offset(0f, r * 0.3f), r * 0.11f, Color(0xFFFF9A3C))
        }
        Scene.Bambu -> {
            val green = Color(0xFF28C864)
            val pct = ((t * 4f) % 100f)
            drawArc(Color(0xFF0A321C), 0f, 360f, false, Offset(-r * 0.9f, -r * 0.9f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * 0.05f))
            drawArc(green, -90f, pct * 3.6f, false, Offset(-r * 0.9f, -r * 0.9f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
            drawRoundRect(green, Offset(-r * 0.3f, -r * 0.72f), Size(r * 0.6f, r * 0.13f), CornerRadius(r * 0.065f, r * 0.065f))
            text(tm, "Printing", Offset(0f, -r * 0.655f), r * 0.08f, Color.Black, true)
            printer(Offset(0f, -r * 0.15f), r * 0.3f, green, pct / 100f, sin(t * 3f))
            text(tm, "Lab X1C", Offset(0f, r * 0.32f), r * 0.17f, Color.White, true)
            val mins = (120 * (1 - pct / 100f)).toInt()
            text(tm, "${mins / 60}h ${mins % 60}m left", Offset(0f, r * 0.56f), r * 0.1f, green)
        }
        Scene.Power -> {
            val ph = t % 6f
            when {
                ph < 2f -> {
                    drawEyes(c, r, accent, 0f, 1f - ((ph / 2f) * 0.85f))
                    text(tm, "Bye for now", Offset(0f, r * 0.55f), r * 0.11f, Color(0xFFFF9A3C), true)
                }
                ph < 4f -> text(tm, "off", Offset.Zero, r * 0.1f, Color.White.copy(alpha = 0.18f))
                else -> drawEyes(c, r, accent, 0f, ((ph - 4f) / 0.5f).coerceIn(0.1f, 1f))
            }
        }
        Scene.Clock -> {
            val h = 10
            val m = (t * 2).toInt() % 60
            text(tm, "%02d:%02d".format(h, m), Offset(0f, -r * 0.05f), r * 0.34f, Color.White, true)
            text(tm, "Saturday 19", Offset(0f, r * 0.32f), r * 0.1f, accent)
            drawArc(accent.copy(alpha = 0.25f), 0f, 360f, false, Offset(-r * 0.86f, -r * 0.86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * 0.03f))
            drawArc(accent, -90f, (t * 6f) % 360f, false, Offset(-r * 0.86f, -r * 0.86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * 0.03f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.menuCard(tm: TextMeasurer, r: Float, accent: Color, name: String, dx: Float) {
    drawCircle(accent.copy(alpha = 0.18f), r * 0.32f, Offset(dx, -r * 0.18f))
    drawCircle(accent, r * 0.32f, Offset(dx, -r * 0.18f), style = Stroke(r * 0.03f))
    listOf(-1, 1).forEach { s -> drawCircle(Color.White.copy(alpha = 0.25f), r * 0.1f, Offset(dx + s * r * 0.62f, -r * 0.18f)) }
    text(tm, name, Offset(dx, r * 0.32f), r * 0.13f, accent, true)
}

private fun DrawScope.powerIcon(r: Float, color: Color) {
    drawArc(color, -60f, 300f, false, Offset(-r, -r * 0.9f), Size(r * 2, r * 2), style = Stroke(r * 0.18f, cap = StrokeCap.Round))
    drawLine(color, Offset(0f, -r * 1.05f), Offset(0f, -r * 0.1f), r * 0.18f, StrokeCap.Round)
}

private fun DrawScope.heart(c: Offset, r: Float, color: Color) {
    drawCircle(color, r * 0.5f, Offset(c.x - r * 0.42f, c.y - r * 0.2f))
    drawCircle(color, r * 0.5f, Offset(c.x + r * 0.42f, c.y - r * 0.2f))
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(c.x - r * 0.9f, c.y - r * 0.05f)
        lineTo(c.x + r * 0.9f, c.y - r * 0.05f)
        lineTo(c.x, c.y + r * 0.85f)
        close()
    }
    drawPath(p, color)
}

/** IRIS's own little printer drawing (frame, head, a part growing on the bed). */
fun DrawScope.printer(c: Offset, r: Float, color: Color, fill: Float, head: Float) {
    val t = r * 0.12f
    drawRoundRect(color, Offset(c.x - r, c.y - r), Size(r * 2, t), CornerRadius(t / 2, t / 2))
    drawRoundRect(color, Offset(c.x - r, c.y - r), Size(t, r * 2), CornerRadius(t / 2, t / 2))
    drawRoundRect(color, Offset(c.x + r - t, c.y - r), Size(t, r * 2), CornerRadius(t / 2, t / 2))
    drawRoundRect(color, Offset(c.x - r * 1.05f, c.y + r - t), Size(r * 2.1f, t), CornerRadius(t / 2, t / 2))
    val railY = c.y - r * 0.35f
    drawLine(color, Offset(c.x - r + t, railY), Offset(c.x + r - t, railY), t * 0.5f)
    val hx = c.x + head * r * 0.55f
    drawRoundRect(color, Offset(hx - r * 0.22f, railY - r * 0.14f), Size(r * 0.44f, r * 0.3f), CornerRadius(4f, 4f))
    val ph = r * 1.0f * fill.coerceIn(0.05f, 1f)
    drawRect(color.copy(alpha = 0.8f), Offset(c.x - r * 0.35f, c.y + r - t - ph), Size(r * 0.7f, ph))
}
