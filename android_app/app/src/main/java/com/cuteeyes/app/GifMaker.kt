package com.cuteeyes.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Turns a GIF into IRIS's own animation format (see Gif.h in the firmware):
 *   - plays the GIF and grabs frames (about 15 per second), centre-cropped to 240 x 240
 *   - finds the best 256 colours for the whole animation (median cut)
 *   - stores each frame only as the pixels that changed since the previous one
 * The same frames are used for the preview in the app, so it shows exactly what IRIS will show.
 */
object GifMaker {
    const val SIZE = 240
    private const val PIXELS = SIZE * SIZE
    private const val MAX_FRAMES = 150
    private const val MAX_BYTES = 1_900_000
    private const val STEP_MS = 66                       // ~15 frames per second
    private const val VIDEO_STEP_MS = 80L                // videos: ~12 frames per second...
    private const val VIDEO_MAX_MS = 8_000L              // ...for the first 8 seconds

    class Result(
        val file: ByteArray,                             // what's sent to IRIS
        val palette: IntArray,                           // 256 ARGB colours (for the preview)
        val frames: List<ByteArray>,                     // colour indices per frame (for the preview)
        val delays: IntArray,                            // ms per frame
    ) {
        /** Rough sending time over Bluetooth (fast connection). */
        val seconds: Int get() = max(5, file.size / 9000)
    }

    /** Blocking and CPU-heavy: run on Dispatchers.Default. Null if it isn't a GIF Android can play. */
    @Suppress("DEPRECATION")
    fun make(gif: ByteArray): Result? {
        val movie = Movie.decodeByteArray(gif, 0, gif.size) ?: return null
        val w = movie.width()
        val h = movie.height()
        if (w <= 0 || h <= 0) return null
        val duration = movie.duration().let { if (it <= 0) STEP_MS else it }

        var step = STEP_MS
        if (duration / step > MAX_FRAMES) step = ceil(duration / MAX_FRAMES.toDouble()).toInt()
        val count = max(1, min(MAX_FRAMES, ceil(duration / step.toDouble()).toInt()))

        // ---- grab frames ----
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val scale = SIZE.toFloat() / min(w, h)
        val raw = ArrayList<IntArray>()
        val delays = ArrayList<Int>()
        for (i in 0 until count) {
            movie.setTime(min(i * step, duration - 1))
            canvas.drawColor(Color.BLACK)
            canvas.save()
            canvas.translate((SIZE - w * scale) / 2f, (SIZE - h * scale) / 2f)
            canvas.scale(scale, scale)
            movie.draw(canvas, 0f, 0f, paint)
            canvas.restore()
            val px = IntArray(PIXELS)
            bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
            if (raw.isNotEmpty() && raw.last().contentEquals(px)) {
                delays[delays.size - 1] += step              // same picture: just show the last one longer
            } else {
                raw.add(px)
                delays.add(step)
            }
        }
        bmp.recycle()
        return build(raw, delays)
    }

    /**
     * A video (MP4 etc.) turned into the same IRIS animation: the first 8 seconds,
     * about 12 frames per second, centre-cropped. Blocking: run on Dispatchers.Default.
     */
    fun fromVideo(context: Context, uri: Uri, progress: (Float) -> Unit = {}): Result? {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
            val step = VIDEO_STEP_MS
            val length = min(durMs, VIDEO_MAX_MS)
            val count = max(1, min(MAX_FRAMES, (length / step).toInt()))
            val raw = ArrayList<IntArray>()
            val delays = ArrayList<Int>()
            val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            for (i in 0 until count) {
                val us = i * step * 1000L
                val frame = (if (Build.VERSION.SDK_INT >= 27)
                    mmr.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, 480, 480)
                else mmr.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)) ?: continue
                val k = SIZE.toFloat() / min(frame.width, frame.height)
                val w = frame.width * k
                val h = frame.height * k
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(frame, null, RectF((SIZE - w) / 2, (SIZE - h) / 2, (SIZE + w) / 2, (SIZE + h) / 2), paint)
                frame.recycle()
                val px = IntArray(PIXELS)
                out.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
                raw.add(px)
                delays.add(step.toInt())
                progress((i + 1f) / count)
            }
            out.recycle()
            if (raw.isEmpty()) return null
            return build(raw, delays)
        } catch (e: Exception) {
            return null
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    /** Frames (240 x 240 ARGB) -> 256 colours -> IRIS's file. */
    private fun build(raw: List<IntArray>, delays: List<Int>): Result {
        // ---- 256 colours for the whole animation ----
        val palette = medianCut(raw)
        val cache = IntArray(32768) { -1 }
        fun indexOf(c: Int): Int {
            val key = ((c shr 9) and 0x7C00) or ((c shr 6) and 0x3E0) or ((c shr 3) and 0x1F)
            var v = cache[key]
            if (v < 0) {
                v = nearest(palette, c)
                cache[key] = v
            }
            return v
        }
        var frames = raw.map { px -> ByteArray(PIXELS) { i -> indexOf(px[i]).toByte() } }
        var frameDelays = delays.toIntArray()

        // ---- encode; if it's too big, drop every second frame and try again ----
        var file = encode(palette, frames, frameDelays)
        while (file.size > MAX_BYTES && frames.size > 1) {
            val keep = frames.indices.filter { it % 2 == 0 }
            val nd = IntArray(keep.size) { k -> frameDelays[keep[k]] + (frameDelays.getOrNull(keep[k] + 1) ?: 0) }
            frames = keep.map { frames[it] }
            frameDelays = nd
            file = encode(palette, frames, frameDelays)
        }
        return Result(file, palette, frames, frameDelays)
    }

    // ------------------------------------------------------------ file format

    private fun encode(palette: IntArray, frames: List<ByteArray>, delays: IntArray): ByteArray {
        val n = frames.size
        val data = ArrayList<ByteArray>()
        var prev = ByteArray(PIXELS)                     // the first frame is compared with all-zero
        for (f in frames) {
            data.add(delta(prev, f))
            prev = f
        }
        val out = ByteArrayOutputStream()
        out.write("IRA1".toByteArray())
        u16(out, n)
        u16(out, SIZE)
        for (c in palette) u16(out, rgb565(c))
        for (d in delays) u16(out, d.coerceIn(20, 65535))
        var offset = 4 + 2 + 2 + 512 + n * 2 + n * 4
        for (d in data) {
            u32(out, offset)
            offset += d.size
        }
        for (d in data) out.write(d)
        return out.toByteArray()
    }

    /** Only what changed: [u16 skip][u16 count][count indices] ... */
    private fun delta(prev: ByteArray, cur: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < PIXELS) {
            val skipStart = i
            while (i < PIXELS && prev[i] == cur[i]) i++
            if (i >= PIXELS) break
            val start = i
            var same = 0
            while (i < PIXELS) {                         // a few unchanged pixels inside a change are cheaper kept in
                if (prev[i] == cur[i]) {
                    same++
                } else {
                    same = 0
                }
                i++
                if (same > 4) break
            }
            val end = i - same
            u16(out, start - skipStart)
            u16(out, end - start)
            out.write(cur, start, end - start)
            i = end
        }
        return out.toByteArray()
    }

    private fun u16(o: ByteArrayOutputStream, v: Int) {
        o.write(v and 0xFF)
        o.write((v shr 8) and 0xFF)
    }

    private fun u32(o: ByteArrayOutputStream, v: Int) {
        u16(o, v and 0xFFFF)
        u16(o, (v ushr 16) and 0xFFFF)
    }

    private fun rgb565(c: Int): Int =
        ((Color.red(c) and 0xF8) shl 8) or ((Color.green(c) and 0xFC) shl 3) or (Color.blue(c) shr 3)

    // ------------------------------------------------------------ colours

    private fun nearest(pal: IntArray, c: Int): Int {
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)
        var best = 0
        var bestD = Int.MAX_VALUE
        for (i in pal.indices) {
            val p = pal[i]
            val dr = Color.red(p) - r
            val dg = Color.green(p) - g
            val db = Color.blue(p) - b
            val d = dr * dr * 2 + dg * dg * 4 + db * db * 3
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    /** Median cut: split the colour box with the widest spread until there are 256. */
    private fun medianCut(frames: List<IntArray>): IntArray {
        val stride = max(1, frames.size * PIXELS / 120_000)
        val samples = ArrayList<Int>()
        var k = 0
        for (f in frames) for (c in f) {
            if (k++ % stride == 0) samples.add(c and 0xFFFFFF)
        }
        val px = samples.toIntArray()
        data class Box(val from: Int, val to: Int)       // [from, to)
        val boxes = ArrayList<Box>()
        boxes.add(Box(0, px.size))
        fun spread(b: Box): Pair<Int, Int> {             // (widest channel 0..2, its range)
            val lo = intArrayOf(255, 255, 255)
            val hi = intArrayOf(0, 0, 0)
            for (i in b.from until b.to) {
                val c = px[i]
                for (ch in 0..2) {
                    val v = (c shr (16 - ch * 8)) and 0xFF
                    if (v < lo[ch]) lo[ch] = v
                    if (v > hi[ch]) hi[ch] = v
                }
            }
            var best = 0
            for (ch in 1..2) if (hi[ch] - lo[ch] > hi[best] - lo[best]) best = ch
            return best to (hi[best] - lo[best])
        }
        while (boxes.size < 256) {
            var pick = -1
            var pickRange = 0
            var pickCh = 0
            for ((i, b) in boxes.withIndex()) {
                if (b.to - b.from < 2) continue
                val (ch, range) = spread(b)
                if (range > pickRange) {
                    pickRange = range
                    pick = i
                    pickCh = ch
                }
            }
            if (pick < 0) break
            val b = boxes[pick]
            val shift = 16 - pickCh * 8
            val sub = px.copyOfRange(b.from, b.to).sortedBy { (it shr shift) and 0xFF }
            for (i in sub.indices) px[b.from + i] = sub[i]
            val mid = b.from + (b.to - b.from) / 2
            boxes[pick] = Box(b.from, mid)
            boxes.add(Box(mid, b.to))
        }
        val pal = IntArray(256) { Color.BLACK }
        for ((i, b) in boxes.withIndex()) {
            if (b.to <= b.from) continue
            var r = 0L
            var g = 0L
            var bl = 0L
            for (j in b.from until b.to) {
                val c = px[j]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                bl += c and 0xFF
            }
            val n = b.to - b.from
            pal[i] = Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
        }
        return pal
    }
}
