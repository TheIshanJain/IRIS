package com.cuteeyes.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Which part of the device to light up. */
enum class IrisPart { None, Screen, Ring, Boot, Usb }

/**
 * IRIS as a little 3D puck: a round screen in a shell with some depth, the BOOT button on the
 * right side and USB-C at the bottom. Drag to spin it. [screen] draws what's on the display, in a
 * circle of radius r around (0, 0).
 *
 * Not a true 3D engine: the shell is stacked ellipses, which looks right for this shape.
 */
@Composable
fun IrisDevice3D(
    modifier: Modifier,
    yaw: Float,                     // radians, negative = turned to show its right side (BOOT)
    pitch: Float,                   // radians, positive = tipped to show its bottom (USB-C)
    shake: Float = 0f,              // sideways jiggle in px
    highlight: IrisPart = IrisPart.None,
    pulse: Float = 0f,              // 0..1 for the highlight
    shell: Color = Color(0xFFE9ECF2),
    accent: Color = Color(0xFF46E1FF),
    onDrag: ((dx: Float, dy: Float) -> Unit)? = null,
    screen: DrawScope.(r: Float) -> Unit,
) {
    var m = modifier
    if (onDrag != null) m = m.pointerInput(Unit) {
        detectDragGestures { change, drag ->
            change.consume()
            onDrag(drag.x, drag.y)
        }
    }
    Canvas(m) {
        val c = Offset(size.width / 2 + shake, size.height / 2)
        val R = size.minDimension * 0.36f          // outer radius of the shell
        val depth = R * 0.42f
        val cy = cos(yaw).coerceAtLeast(0.15f)
        val cp = cos(pitch).coerceAtLeast(0.15f)
        val rx = R * cy
        val ry = R * cp
        // back of the shell sits "behind" the face: offset opposite to the side we see
        val v = Offset(-sin(yaw) * depth, sin(pitch) * depth)

        // soft shadow
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent), Offset(c.x, c.y + R * 1.15f), R * 1.1f),
            Offset(c.x - R * 1.1f, c.y + R * 0.95f), Size(R * 2.2f, R * 0.4f),
        )

        // the side of the shell: ellipses from the back to the front, darker at the back
        val steps = 26
        val dark = lerp(shell, Color.Black, 0.45f)
        for (k in steps downTo 1) {
            val f = k / steps.toFloat()
            val o = Offset(c.x + v.x * f, c.y + v.y * f)
            drawOval(lerp(lerp(shell, Color.Black, 0.12f), dark, f), Offset(o.x - rx, o.y - ry), Size(rx * 2, ry * 2))
        }

        // BOOT button on the right side (visible when the back of the shell shows on the right)
        val bootA = 0.18f                // just below the middle of the right edge
        val bootFront = Offset(c.x + rx * cos(bootA), c.y + ry * sin(bootA))
        val bootPos = Offset(bootFront.x + v.x * 0.5f, bootFront.y + v.y * 0.5f)
        if (v.x > depth * 0.05f) {
            val vis = abs(sin(yaw)).coerceIn(0f, 1f)
            val bw = R * 0.07f + R * 0.06f * vis
            val bh = R * 0.20f * cp
            drawRoundRect(
                lerp(shell, Color.Black, 0.55f), Offset(bootPos.x - bw / 2, bootPos.y - bh / 2), Size(bw, bh), CornerRadius(bw / 2, bw / 2),
            )
            if (highlight == IrisPart.Boot) {
                drawCircle(accent.copy(alpha = 0.25f + 0.35f * pulse), R * (0.16f + 0.06f * pulse), bootPos)
                drawCircle(accent, R * (0.16f + 0.06f * pulse), bootPos, style = Stroke(R * 0.02f))
            }
        }
        // USB-C at the bottom (visible when the shell's underside shows)
        if (v.y > depth * 0.05f) {
            val up = Offset(c.x + v.x * 0.5f, c.y + ry + v.y * 0.5f)
            val uw = R * 0.26f * cy
            val uh = R * 0.05f + R * 0.05f * abs(sin(pitch))
            drawRoundRect(Color(0xFF2A2D35), Offset(up.x - uw / 2, up.y - uh / 2), Size(uw, uh), CornerRadius(uh / 2, uh / 2))
            if (highlight == IrisPart.Usb) drawCircle(accent, R * (0.2f + 0.05f * pulse), up, style = Stroke(R * 0.02f))
        }

        // the face: shell, bezel, glass
        drawOval(shell, Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
        drawOval(
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.6f), Color.Transparent), Offset(c.x - rx, c.y - ry), Offset(c.x + rx, c.y + ry)),
            Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2),
        )
        val bez = 0.9f
        drawOval(Color(0xFF16181D), Offset(c.x - rx * bez, c.y - ry * bez), Size(rx * 2 * bez, ry * 2 * bez))
        val sr = 0.84f
        val screenR = R * sr
        val clip = Path().apply { addOval(Rect(c.x - rx * sr, c.y - ry * sr, c.x + rx * sr, c.y + ry * sr)) }
        clipPath(clip) {
            drawRect(Color.Black, Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
            withTransform({
                translate(c.x, c.y)
                scale(cy, cp, Offset.Zero)
            }) {
                screen(screenR)
            }
        }
        // glass reflection
        drawArc(
            Color.White.copy(alpha = 0.10f), 200f, 70f, false,
            Offset(c.x - rx * sr * 0.92f, c.y - ry * sr * 0.92f), Size(rx * sr * 1.84f, ry * sr * 1.84f), style = Stroke(R * 0.05f),
        )
        when (highlight) {
            IrisPart.Screen -> drawOval(accent.copy(alpha = 0.5f + 0.5f * pulse), Offset(c.x - rx * 0.95f, c.y - ry * 0.95f), Size(rx * 1.9f, ry * 1.9f), style = Stroke(R * 0.03f))
            IrisPart.Ring -> drawOval(accent.copy(alpha = 0.4f + 0.6f * pulse), Offset(c.x - rx * (sr + 0.04f), c.y - ry * (sr + 0.04f)), Size(rx * 2 * (sr + 0.04f), ry * 2 * (sr + 0.04f)), style = Stroke(R * 0.025f))
            else -> {}
        }
    }
}
