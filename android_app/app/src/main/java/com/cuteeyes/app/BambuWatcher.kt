package com.cuteeyes.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.zip.ZipFile
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.min

/** One printer as the user set it up in the app. */
data class BambuConfig(val name: String, val ip: String, val serial: String, val code: String) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("ip", ip).put("serial", serial).put("code", code)

    companion object {
        fun from(o: JSONObject) = BambuConfig(o.optString("name"), o.optString("ip"), o.optString("serial"), o.optString("code"))
    }
}

/** What a printer is doing right now. */
data class BambuStatus(
    val online: Boolean = false,
    val state: String = "",              // IDLE, PREPARE, RUNNING, PAUSE, FINISH, FAILED ...
    val pct: Int = 0,
    val remain: Int = -1,                // minutes
    val layer: Int = 0, val layers: Int = 0,
    val nozzle: Int = 0, val nozzleT: Int = 0, val bed: Int = 0, val bedT: Int = 0,
    val speed: Int = 0,
    val job: String = "",
    val gcodeFile: String = "",
    val problem: String? = null,         // why we can't reach it
) {
    val printing: Boolean get() = state == "RUNNING" || state == "PREPARE" || state == "PAUSE" || state == "SLICING"

    /** Only the things worth telling IRIS about (temperatures to the degree, etc.). */
    fun forIris(i: Int): JSONObject = JSONObject().put("cmd", "bambu").put("i", i).put("on", online).put("st", state)
        .put("pct", pct).put("rem", remain).put("lay", layer).put("tl", layers)
        .put("nz", nozzle).put("nzt", nozzleT).put("bd", bed).put("bdt", bedT).put("spd", speed).put("job", job.take(40))
}

/**
 * Bambu monitor: talks to up to 10 Bambu Lab printers on the local network and passes a
 * small status for each to IRIS. Read-only: it never sends a printer anything but
 * "send me your full status".
 *
 * Per printer: MQTT over TLS on port 8883, user "bblp", password = the printer's access code,
 * topic device/<serial>/report. The job's preview picture comes from the print file on the
 * printer (FTPS, port 990) - on newer firmware that may need the printer's Developer Mode.
 */
object BambuWatcher {
    const val MAX = 10

    val printers = MutableStateFlow<List<BambuConfig>>(emptyList())
    val statuses = MutableStateFlow<Map<Int, BambuStatus>>(emptyMap())
    val pictures = MutableStateFlow<Map<Int, Bitmap>>(emptyMap())

    private lateinit var ctx: Context
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableListOf<Job>()
    private val pictureFor = mutableMapOf<Int, String>()      // which job each picture belongs to
    private val live = mutableMapOf<Int, MiniMqtt>()            // open connections (closed on changes)
    @Volatile private var gen = 0                               // bumps when the printer list changes

    fun init(context: Context) {
        if (::ctx.isInitialized) return
        ctx = context.applicationContext
        prefs = ctx.getSharedPreferences("bambu", Context.MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("printers", "[]")) } catch (e: Exception) { JSONArray() }
        printers.value = (0 until minOf(arr.length(), MAX)).map { BambuConfig.from(arr.getJSONObject(it)) }
        restartAll()
    }

    fun save(list: List<BambuConfig>) {
        val l = list.take(MAX)
        val arr = JSONArray()
        l.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("printers", arr.toString()).apply()
        printers.value = l
        restartAll()
        Iris.sendBambuAll()
    }

    fun put(index: Int?, p: BambuConfig) {
        val l = printers.value.toMutableList()
        if (index == null || index !in l.indices) l.add(p) else l[index] = p
        save(l)
    }

    fun remove(index: Int) {
        val l = printers.value.toMutableList()
        if (index in l.indices) l.removeAt(index)
        save(l)
    }

    private fun restartAll() {
        gen++
        synchronized(live) {
            live.values.forEach { it.close() }               // unblocks their reads
            live.clear()
        }
        jobs.forEach { it.cancel() }
        jobs.clear()
        statuses.value = emptyMap()
        pictures.value = emptyMap()
        pictureFor.clear()
        val g = gen
        printers.value.forEachIndexed { i, p -> jobs.add(scope.launch { watch(i, p, g) }) }
    }

    // ------------------------------------------------------------------ one printer

    private suspend fun watch(i: Int, p: BambuConfig, g: Int) {
        var wait = 5_000L
        while (gen == g) {
            val merged = JSONObject()
            try {
                MiniMqtt(p.ip.trim(), "bblp", p.code.trim()).use { m ->
                    synchronized(live) { live[i] = m }
                    m.connect()
                    val serial = p.serial.trim().uppercase()
                    m.subscribe("device/$serial/report")
                    m.publish("device/$serial/request", """{"pushing":{"sequence_id":"0","command":"pushall"}}""")
                    wait = 5_000L
                    var lastRx = System.currentTimeMillis()
                    var lastPushAll = lastRx
                    while (gen == g) {
                        val msg = try {
                            m.read()
                        } catch (e: SocketTimeoutException) {
                            null
                        }
                        val now = System.currentTimeMillis()
                        if (msg == null) {
                            if (now - lastRx > 90_000) throw Exception("No reply from the printer")
                            m.ping()
                            continue
                        }
                        lastRx = now
                        val print = try { JSONObject(String(msg, Charsets.UTF_8)).optJSONObject("print") } catch (e: Exception) { null }
                        if (print != null) {
                            val keys = print.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                merged.put(k, print.get(k))           // P1 / A1 printers only send what changed
                            }
                            publish(i, p, statusFrom(merged), g)
                        }
                        if (now - lastPushAll > 300_000) {          // a full refresh now and then
                            lastPushAll = now
                            m.publish("device/$serial/request", """{"pushing":{"sequence_id":"0","command":"pushall"}}""")
                        }
                    }
                }
            } catch (e: Exception) {
                if (gen != g) return
                val why = when {
                    e is java.net.ConnectException || e is java.net.NoRouteToHostException -> "can't reach ${p.ip} - same Wi-Fi?"
                    e.message?.contains("access code", true) == true -> "the printer refused the access code"
                    e is SocketTimeoutException -> "no answer from ${p.ip}"
                    else -> e.message ?: "connection lost"
                }
                val before = statuses.value[i] ?: BambuStatus()
                publish(i, p, before.copy(online = false, problem = why), g)
            }
            delay(wait)
            wait = minOf(wait * 2, 60_000L)
        }
    }

    private fun statusFrom(o: JSONObject) = BambuStatus(
        online = true,
        state = o.optString("gcode_state", ""),
        pct = o.optInt("mc_percent", 0),
        remain = o.optInt("mc_remaining_time", -1),
        layer = o.optInt("layer_num", 0),
        layers = o.optInt("total_layer_num", 0),
        nozzle = o.optDouble("nozzle_temper", 0.0).toInt(),
        nozzleT = o.optDouble("nozzle_target_temper", 0.0).toInt(),
        bed = o.optDouble("bed_temper", 0.0).toInt(),
        bedT = o.optDouble("bed_target_temper", 0.0).toInt(),
        speed = o.optInt("spd_lvl", 0),
        job = o.optString("subtask_name", ""),
        gcodeFile = o.optString("gcode_file", ""),
    )

    private suspend fun publish(i: Int, p: BambuConfig, s: BambuStatus, g: Int) {
        if (gen != g) return                                    // an old connection after a change
        val before = statuses.value[i]
        if (before == s) return
        statuses.value = statuses.value + (i to s)
        // print finished / failed: phone notification + pop-up on IRIS
        if (before != null && before.online && s.online && before.printing && (s.state == "FINISH" || s.state == "FAILED")) {
            val ok = s.state == "FINISH"
            withContext(Dispatchers.Main) {
                IrisService.alert(
                    ctx, if (ok) "Print done: ${p.name}" else "Print failed: ${p.name}",
                    s.job.ifBlank { if (ok) "Your print is ready." else "Check the printer." }, 20 + i,
                )
                Iris.sendBambuAlert(i, if (ok) "done" else "failed")
            }
        }
        withContext(Dispatchers.Main) { Iris.sendBambuStatus(i, s) }
        // a new job: fetch its preview picture (once)
        val key = s.job + "|" + s.gcodeFile
        if (s.online && s.job.isNotBlank() && pictureFor[i] != key) {
            pictureFor[i] = key
            scope.launch { fetchPicture(i, p, s) }
        }
    }

    private suspend fun fetchPicture(i: Int, p: BambuConfig, s: BambuStatus) {
        val bmp = try { BambuFtp.preview(p.ip.trim(), p.code.trim(), s.job, s.gcodeFile, ctx.cacheDir) } catch (e: Exception) { null }
        if (bmp == null) {
            pictures.value = pictures.value - i
            withContext(Dispatchers.Main) { Iris.clearBambuPicture(i) }
            return
        }
        val small = forIris(bmp)
        pictures.value = pictures.value + (i to small)
        withContext(Dispatchers.Main) { Iris.sendBambuPicture(i, small) }
    }

    /** The job picture on IRIS's dark plate, 96 x 96, kept whole (no cropping). */
    private fun forIris(src: Bitmap): Bitmap {
        val n = 96
        val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.rgb(18, 20, 26))
        val k = min(n.toFloat() / src.width, n.toFloat() / src.height)
        val w = src.width * k
        val h = src.height * k
        c.drawBitmap(src, null, RectF((n - w) / 2, (n - h) / 2, (n + w) / 2, (n + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** 96 x 96 RGB565, little-endian: what IRIS draws directly. */
    fun rgb565(b: Bitmap): ByteArray {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        val out = ByteArray(px.size * 2)
        for (i in px.indices) {
            val c = px[i]
            val v = ((Color.red(c) and 0xF8) shl 8) or ((Color.green(c) and 0xFC) shl 3) or (Color.blue(c) shr 3)
            out[2 * i] = (v and 0xFF).toByte()
            out[2 * i + 1] = (v shr 8).toByte()
        }
        return out
    }
}

// ====================================================================== TLS that accepts the printer's own certificate

internal object PrinterTls {
    val context: SSLContext by lazy {
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(trustAll), SecureRandom()) }
    }
}

// ====================================================================== a tiny MQTT 3.1.1 client (just what we need)

internal class MiniMqtt(private val host: String, private val user: String, private val pass: String) : AutoCloseable {
    private var sock: SSLSocket? = null
    private lateinit var inp: DataInputStream
    private lateinit var out: OutputStream

    fun connect() {
        val s = PrinterTls.context.socketFactory.createSocket() as SSLSocket
        sock = s
        s.connect(InetSocketAddress(host, 8883), 8000)
        s.soTimeout = 20_000
        s.startHandshake()
        inp = DataInputStream(s.inputStream.buffered())
        out = s.outputStream
        val body = ByteArrayOutputStream()
        str(body, "MQTT")
        body.write(4)                                    // protocol level 3.1.1
        body.write(0xC2)                                 // user name + password + clean session
        body.write(0); body.write(60)                    // keep alive 60 s
        str(body, "iris-" + (System.currentTimeMillis() % 1_000_000))
        str(body, user)
        str(body, pass)
        packet(0x10, body.toByteArray())
        val (type, data) = readPacket()
        if (type != 2 || data.size < 2) throw Exception("not an MQTT printer")
        if (data[1].toInt() != 0) throw Exception("refused: wrong access code?")
    }

    fun subscribe(topic: String) {
        val b = ByteArrayOutputStream()
        b.write(0); b.write(1)                           // packet id 1
        str(b, topic)
        b.write(0)                                       // QoS 0
        packet(0x82, b.toByteArray())
    }

    fun publish(topic: String, payload: String) {
        val b = ByteArrayOutputStream()
        str(b, topic)
        b.write(payload.toByteArray(Charsets.UTF_8))
        packet(0x30, b.toByteArray())
    }

    fun ping() = packet(0xC0, ByteArray(0))

    /** The payload of the next PUBLISH (other packets are skipped). */
    fun read(): ByteArray {
        while (true) {
            val (type, data) = readPacket()
            if (type != 3 || data.size < 2) continue
            val tlen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
            val start = 2 + tlen + (if (lastQos > 0) 2 else 0)
            if (start > data.size) continue
            return data.copyOfRange(start, data.size)
        }
    }

    private var lastQos = 0

    private fun readPacket(): Pair<Int, ByteArray> {
        val h = inp.readUnsignedByte()
        var len = 0
        var mul = 1
        for (k in 0 until 4) {
            val b = inp.readUnsignedByte()
            len += (b and 0x7F) * mul
            if (b and 0x80 == 0) break
            mul *= 128
        }
        if (len > 4_000_000) throw Exception("message too big")
        val data = ByteArray(len)
        inp.readFully(data)
        lastQos = (h shr 1) and 3
        return (h shr 4) to data
    }

    @Synchronized
    private fun packet(header: Int, body: ByteArray) {
        val b = ByteArrayOutputStream()
        b.write(header)
        var len = body.size
        do {
            var d = len % 128
            len /= 128
            if (len > 0) d = d or 0x80
            b.write(d)
        } while (len > 0)
        b.write(body)
        out.write(b.toByteArray())
        out.flush()
    }

    private fun str(b: ByteArrayOutputStream, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        b.write(bytes.size shr 8); b.write(bytes.size and 0xFF)
        b.write(bytes)
    }

    override fun close() {
        try { sock?.close() } catch (_: Exception) {}
    }
}

// ====================================================================== the job's preview picture (FTPS, port 990)

internal object BambuFtp {
    private const val MAX_FILE = 80L * 1024 * 1024

    fun preview(ip: String, code: String, job: String, gcodeFile: String, cacheDir: File): Bitmap? {
        val f = PrinterTls.context.socketFactory
        val ctrl = f.createSocket() as SSLSocket
        ctrl.use { c ->
            c.connect(InetSocketAddress(ip, 990), 8000)
            c.soTimeout = 15_000
            c.startHandshake()
            val r = BufferedReader(InputStreamReader(c.inputStream))
            val w = c.outputStream
            fun reply(): Int {
                while (true) {
                    val line = r.readLine() ?: throw Exception("FTP closed")
                    if (line.length >= 4 && line[3] == ' ' && line.substring(0, 3).all { it.isDigit() }) return line.substring(0, 3).toInt()
                }
            }
            fun cmd(s: String): Int {
                w.write("$s\r\n".toByteArray())
                w.flush()
                return reply()
            }
            var lastPasv = ""
            fun pasvCmd(s: String): Int {
                w.write("$s\r\n".toByteArray()); w.flush()
                while (true) {
                    val line = r.readLine() ?: throw Exception("FTP closed")
                    if (line.length >= 4 && line[3] == ' ' && line.substring(0, 3).all { it.isDigit() }) {
                        lastPasv = line
                        return line.substring(0, 3).toInt()
                    }
                }
            }
            /** Opens a data connection, sends [command], hands the stream to [read]. */
            fun <T> transfer(command: String, read: (java.io.InputStream) -> T): T? {
                if (pasvCmd("PASV") != 227) return null
                val nums = Regex("\\((\\d+),(\\d+),(\\d+),(\\d+),(\\d+),(\\d+)\\)").find(lastPasv)?.groupValues ?: return null
                val port = nums[5].toInt() * 256 + nums[6].toInt()
                val raw = Socket()
                raw.connect(InetSocketAddress(ip, port), 8000)
                // same host + port as the control connection, so the TLS session is re-used (the printer insists)
                val data = f.createSocket(raw, ip, 990, true) as SSLSocket
                data.soTimeout = 20_000
                return data.use { d ->
                    w.write("$command\r\n".toByteArray()); w.flush()
                    val code150 = reply()
                    if (code150 != 150 && code150 != 125) return null
                    d.startHandshake()
                    val result = read(d.inputStream)
                    d.close()
                    reply()                                   // 226 transfer complete
                    result
                }
            }

            if (reply() != 220) return null
            if (cmd("USER bblp") != 331) return null
            if (cmd("PASS $code") != 230) return null
            cmd("PBSZ 0")
            cmd("PROT P")
            cmd("TYPE I")

            // find the job's .3mf
            val want = job.lowercase()
            var path: String? = null
            for (dir in listOf("/", "/cache", "/model")) {
                val names = transfer("NLST $dir") { s -> s.bufferedReader().readLines() } ?: continue
                val match = names.map { it.substringAfterLast('/') }.filter { it.lowercase().endsWith(".3mf") }
                    .sortedBy { n -> if (n.lowercase().startsWith(want)) 0 else 1 }
                    .firstOrNull { it.lowercase().startsWith(want) || it.lowercase().contains(want) }
                if (match != null) {
                    path = (if (dir == "/") "/" else "$dir/") + match
                    break
                }
            }
            if (path == null) return null
            val tmp = File(cacheDir, "bambu_job.3mf")
            val ok = transfer("RETR $path") { s ->
                var total = 0L
                tmp.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = s.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_FILE) return@transfer false
                        o.write(buf, 0, n)
                    }
                }
                true
            } ?: false
            cmd("QUIT")
            if (!ok) return null
            return try {
                ZipFile(tmp).use { z ->
                    val plate = Regex("plate_(\\d+)").find(gcodeFile)?.groupValues?.get(1) ?: "1"
                    val entry = z.getEntry("Metadata/plate_$plate.png")
                        ?: z.getEntry("Metadata/plate_1.png")
                        ?: z.entries().toList().firstOrNull { it.name.startsWith("Metadata/plate_") && it.name.endsWith(".png") && !it.name.contains("small") }
                        ?: return null
                    z.getInputStream(entry).use { BitmapFactory.decodeStream(it) }
                }
            } finally {
                tmp.delete()
            }
        }
    }
}
