package com.cuteeyes.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Same colours as the battery ring on IRIS: teal (full) -> green -> yellow -> orange -> red. */
fun batteryRingColor(pct: Int): Color {
    val p = floatArrayOf(0f, 20f, 45f, 75f, 100f)
    val c = arrayOf(
        floatArrayOf(255f, 45f, 60f), floatArrayOf(255f, 140f, 40f), floatArrayOf(245f, 215f, 60f),
        floatArrayOf(60f, 230f, 120f), floatArrayOf(40f, 220f, 210f),
    )
    val v = pct.coerceIn(0, 100).toFloat()
    var i = 0
    while (i < 3 && v > p[i + 1]) i++
    val t = ((v - p[i]) / (p[i + 1] - p[i])).coerceIn(0f, 1f)
    fun mix(k: Int) = (c[i][k] + (c[i + 1][k] - c[i][k]) * t) / 255f
    return Color(mix(0), mix(1), mix(2))
}

/** Two rounded eyes, like IRIS's default face. look = -1..1 (left/right), open = 0..1. */
fun DrawScope.drawEyes(center: Offset, r: Float, color: Color, look: Float = 0f, open: Float = 1f) {
    val w = r * 0.30f
    val h = r * 0.62f * open.coerceIn(0.08f, 1f)
    val gap = r * 0.36f
    listOf(center.x - gap, center.x + gap).forEach { cx ->
        drawRoundRect(
            color, Offset(cx - w / 2 + look * r * 0.12f, center.y - h / 2), Size(w, h), CornerRadius(w / 2, w / 2),
        )
    }
}

/** The battery ring round the edge of a round screen, as IRIS draws it. */
fun DrawScope.drawBatteryRing(center: Offset, r: Float, pct: Int, charging: Boolean = false, shimmer: Float = 0f) {
    val col = batteryRingColor(pct)
    val sw = r * 0.06f
    val rr = r - sw / 2
    val tl = Offset(center.x - rr, center.y - rr)
    val sz = Size(rr * 2, rr * 2)
    drawArc(col.copy(alpha = 0.14f), 0f, 360f, false, tl, sz, style = Stroke(sw))
    val sweep = (pct.coerceIn(2, 100) * 3.6f)
    drawArc(col.copy(alpha = 0.35f), -90f, sweep, false, Offset(tl.x + sw, tl.y + sw), Size(sz.width - 2 * sw, sz.height - 2 * sw), style = Stroke(sw * 0.8f))
    drawArc(col, -90f, sweep, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
    if (charging) {
        val pos = (shimmer % 1f) * sweep
        drawArc(Color.White.copy(alpha = 0.8f), -90f + (pos - 20f).coerceAtLeast(0f), 20f.coerceAtMost(pos), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

/** A small live IRIS: black round screen, blinking eyes, battery ring. */
@Composable
fun IrisMini(size: Dp, accent: Color, batteryPct: Int?, charging: Boolean = false) {
    val t = rememberInfiniteTransition(label = "mini")
    val blink by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "blink")
    val look by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(5200), RepeatMode.Reverse), label = "look")
    val shim by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "shim")
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(Color(0xFF1A1C22), r)
        drawCircle(Color.Black, r * 0.9f)
        val open = if (blink in 0.93f..0.97f) 0.1f else 1f
        drawEyes(center, r * 0.9f, accent, look * 0.6f, open)
        if (batteryPct != null && batteryPct >= 0) drawBatteryRing(center, r * 0.9f, batteryPct, charging, shim)
    }
}

/** Phone ↔ IRIS ↔ router, for the Wi-Fi page. state: "connected", "connecting", "off", other = disconnected */
@Composable
fun WifiHero(state: String, accent: Color, dim: Color, strength: Int) {
    val t = rememberInfiniteTransition(label = "wifi")
    val wave by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "wave")
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val w = size.width
        val cy = size.height / 2
        val irisC = Offset(w * 0.22f, cy)
        val routerC = Offset(w * 0.78f, cy + 10f)
        val on = state == "connected"
        val col = when (state) {
            "connected" -> accent
            "connecting" -> Color(0xFFF5C542)
            else -> dim
        }
        // IRIS
        drawCircle(Color(0xFF1A1C22), 40.dp.toPx(), irisC)
        drawCircle(Color.Black, 35.dp.toPx(), irisC)
        drawEyes(irisC, 35.dp.toPx(), accent)
        // router: box + two antennas
        val rw = 64.dp.toPx()
        val rh = 22.dp.toPx()
        drawRoundRect(dim.copy(alpha = 0.5f), Offset(routerC.x - rw / 2, routerC.y - rh / 2), Size(rw, rh), CornerRadius(8f, 8f))
        listOf(-1, 1).forEach { s ->
            drawLine(dim.copy(alpha = 0.5f), Offset(routerC.x + s * rw * 0.3f, routerC.y - rh / 2), Offset(routerC.x + s * rw * 0.38f, routerC.y - rh / 2 - 20.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
        }
        for (k in 0 until 3) drawCircle(if (on) accent else dim, 2.5.dp.toPx(), Offset(routerC.x - 14f + k * 14f, routerC.y))
        // the link between them
        val a = Offset(irisC.x + 48.dp.toPx(), cy)
        val b = Offset(routerC.x - rw / 2 - 8.dp.toPx(), cy)
        if (state == "off") {
            drawLine(dim.copy(alpha = 0.4f), a, b, 3.dp.toPx(), StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 12f)))
            val m = Offset((a.x + b.x) / 2, cy)
            drawLine(Color(0xFFFF5A6A), Offset(m.x - 10f, m.y - 10f), Offset(m.x + 10f, m.y + 10f), 4.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFFFF5A6A), Offset(m.x + 10f, m.y - 10f), Offset(m.x - 10f, m.y + 10f), 4.dp.toPx(), StrokeCap.Round)
        } else {
            drawLine(col.copy(alpha = 0.25f), a, b, 3.dp.toPx(), StrokeCap.Round)
            if (on || state == "connecting") {
                for (k in 0 until 3) {
                    val f = (wave + k / 3f) % 1f
                    drawCircle(col.copy(alpha = 1f - f * 0.6f), 4.dp.toPx(), Offset(b.x + (a.x - b.x) * f, cy))
                }
            }
        }
        // signal arcs over IRIS
        val bars = when {
            !on -> 0
            strength >= -55 -> 3
            strength >= -67 -> 2
            else -> 1
        }
        for (k in 1..3) {
            val rr = (8 + k * 8).dp.toPx()
            drawArc(
                if (k <= bars) col else dim.copy(alpha = 0.25f), 225f, 90f, false,
                Offset(irisC.x - rr, irisC.y - 46.dp.toPx() - rr), Size(rr * 2, rr * 2), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/** A tiny analog clock (for the Clock styles tile). */
fun DrawScope.miniClock(center: Offset, r: Float, color: Color, t: Float) {
    drawCircle(Color.Black, r, center)
    drawCircle(color.copy(alpha = 0.5f), r, center, style = Stroke(r * 0.08f))
    for (i in 0 until 12) {
        val a = i / 12f * 2 * PI.toFloat()
        drawCircle(color.copy(alpha = 0.6f), r * 0.04f, Offset(center.x + cos(a) * r * 0.8f, center.y + sin(a) * r * 0.8f))
    }
    val ha = (t * 0.1f) * 2 * PI.toFloat() - PI.toFloat() / 2
    val ma = t * 2 * PI.toFloat() - PI.toFloat() / 2
    drawLine(color, center, Offset(center.x + cos(ha) * r * 0.45f, center.y + sin(ha) * r * 0.45f), r * 0.09f, StrokeCap.Round)
    drawLine(color, center, Offset(center.x + cos(ma) * r * 0.7f, center.y + sin(ma) * r * 0.7f), r * 0.06f, StrokeCap.Round)
}

/** Headphones over a pair of eyes. */
fun DrawScope.headphones(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        addArc(androidx.compose.ui.geometry.Rect(center.x - r * 0.85f, center.y - r * 0.95f, center.x + r * 0.85f, center.y + r * 0.75f), 180f, 180f)
    }
    drawPath(path, color, style = Stroke(r * 0.1f, cap = StrokeCap.Round))
    listOf(-1, 1).forEach { s ->
        drawRoundRect(color, Offset(center.x + s * r * 0.85f - r * 0.14f, center.y - r * 0.2f), Size(r * 0.28f, r * 0.5f), CornerRadius(r * 0.1f, r * 0.1f))
    }
}
