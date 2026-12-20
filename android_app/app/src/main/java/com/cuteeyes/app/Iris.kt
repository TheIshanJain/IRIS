package com.cuteeyes.app

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import android.app.Notification
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.service.notification.StatusBarNotification
import android.util.Base64
import com.cuteeyes.app.ble.BleClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.Normalizer

// ============================================================ data

enum class Stage { Disconnected, Connecting, NeedsPin, Ready }

data class DeviceStatus(
    val name: String, val firmware: String, val wifi: String, val ssid: String, val ip: String,
    val rssi: Int, val saved: Int, val ota: String, val latest: String,
    val battery: Int, val batteryVolts: Double, val batteryState: String,
    val expression: String, val expressionTheme: Int, val screen: String,
    val saver: Boolean, val wifiOn: Boolean,
) {
    val online get() = wifi == "connected"
    val wifiOff get() = wifi == "off"

    companion object {
        fun from(o: JSONObject) = DeviceStatus(
            name = o.optString("name"), firmware = o.optString("fw", "?"),
            wifi = o.optString("wifi", "disconnected"), ssid = o.optString("ssid"), ip = o.optString("ip"),
            rssi = o.optInt("rssi"), saved = o.optInt("saved"), ota = o.optString("ota", "idle"),
            latest = o.optString("latest"), battery = o.optInt("bat", -1), batteryVolts = o.optDouble("batV", 0.0),
            batteryState = o.optString("batState", "none"), expression = o.optString("expr"),
            expressionTheme = o.optInt("exprTheme", 1), screen = o.optString("screen", "eyes"),
            saver = o.optBoolean("saver"), wifiOn = o.optBoolean("wifiOn", true),
        )
    }
}

data class DeviceSettings(
    val brightness: Int = 200, val labels: Boolean = true, val auto: Boolean = true,
    val shake: Boolean = true, val sens: Int = 5, val shakeRandom: Boolean = false,
    val name: String = "", val screenTimeout: Int = 300, val clockAfter: Int = 60,
    val eyeTheme: Int = 1, val notifyOn: Boolean = true, val notifySecs: Int = 8, val city: String = "",
    val clockStyle: Int = 0, val aodOn: Boolean = false, val aodMode: Int = 0, val aodExpr: String = "Happy",
    val aodEvery: Int = 30, val aodDim: Boolean = true, val wifiOn: Boolean = true, val hasPhoto: Boolean = false,
    val hasGif: Boolean = false, val navDir: Int = 0, val battRing: Int = 1,
) {
    companion object {
        fun from(o: JSONObject) = DeviceSettings(
            brightness = o.optInt("brightness", 200), labels = o.optBoolean("labels", true),
            auto = o.optBoolean("auto", true), shake = o.optBoolean("shake", true), sens = o.optInt("sens", 5),
            shakeRandom = o.optBoolean("shakeRandom"), name = o.optString("name"),
            screenTimeout = o.optInt("screenTimeout", 300), clockAfter = o.optInt("clockAfter", 60),
            eyeTheme = o.optInt("eyeTheme", 1), notifyOn = o.optBoolean("notifyOn", true),
            notifySecs = o.optInt("notifySecs", 8), city = o.optString("city"),
            clockStyle = o.optInt("clockStyle", 0), aodOn = o.optBoolean("aodOn"), aodMode = o.optInt("aodMode", 0),
            aodExpr = o.optString("aodExpr", "Happy"), aodEvery = o.optInt("aodEvery", 30),
            aodDim = o.optBoolean("aodDim", true), wifiOn = o.optBoolean("wifiOn", true),
            hasPhoto = o.optBoolean("hasPhoto"),
            hasGif = o.optBoolean("hasGif"), navDir = o.optInt("navDir", 0), battRing = o.optInt("battRing", 1),
        )
    }
}

data class DeviceInfo(
    val timeValid: Boolean, val time: String, val date: String, val haveLoc: Boolean, val location: String,
    val manual: Boolean, val greet: String, val haveWeather: Boolean, val temp: Double, val feels: Double,
    val humidity: Double, val wind: Double, val tmax: Double, val tmin: Double, val text: String,
    val code: Int, val isDay: Boolean, val sunrise: String, val sunset: String,
) {
    companion object {
        fun from(o: JSONObject) = DeviceInfo(
            timeValid = o.optBoolean("valid"), time = o.optString("time"), date = o.optString("date"),
            haveLoc = o.optBoolean("haveLoc"), location = o.optString("loc"), manual = o.optBoolean("manual"),
            greet = o.optString("greet", "Hello"), haveWeather = o.optBoolean("have"),
            temp = o.optDouble("temp", 0.0), feels = o.optDouble("feels", 0.0), humidity = o.optDouble("hum", 0.0),
            wind = o.optDouble("wind", 0.0), tmax = o.optDouble("tmax", 0.0), tmin = o.optDouble("tmin", 0.0),
            text = o.optString("text"), code = o.optInt("code", -1), isDay = o.optBoolean("isDay", true),
            sunrise = o.optString("sunrise"), sunset = o.optString("sunset"),
        )
    }
}

data class EyeTheme(val id: Int, val name: String, val description: String, val expressions: List<String>)
data class WifiNet(val ssid: String, val rssi: Int, val secure: Boolean)
data class SeenApp(val pkg: String, val label: String)
data class ExpressionCatalog(val names: List<String>, val themes: List<Int>, val themeNames: List<String>)

// ============================================================ the shared brain

/**
 * One shared object for the whole app process: the Bluetooth link, everything the
 * device reports, and all commands. The screens, the background service and the
 * notification reader all use it, so the connection survives closing the app.
 */
object Iris {

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    lateinit var ble: BleClient
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val stage = MutableStateFlow(Stage.Disconnected)
    val status = MutableStateFlow<DeviceStatus?>(null)
    val settings = MutableStateFlow<DeviceSettings?>(null)
    val info = MutableStateFlow<DeviceInfo?>(null)
    val themes = MutableStateFlow<List<EyeTheme>>(emptyList())
    val saved = MutableStateFlow<List<String>>(emptyList())
    val nearby = MutableStateFlow<List<WifiNet>>(emptyList())
    val wifiScanning = MutableStateFlow(false)
    val otaProgress = MutableStateFlow<Int?>(null)
    val appThemeId = MutableStateFlow("neon")
    val listenerConnected = MutableStateFlow(false)

    // developer
    val devUnlocked = MutableStateFlow(false)
    val devStatus = MutableStateFlow<JSONObject?>(null)
    val expressions = MutableStateFlow<ExpressionCatalog?>(null)
    val logs = MutableStateFlow<List<String>>(emptyList())
    val fwProgress = MutableStateFlow<Float?>(null)
    val photoProgress = MutableStateFlow<Float?>(null)

    // GIF (2.3): prepared on the phone (with a preview), then sent
    val gifBusy = MutableStateFlow(false)
    val gifPrepared = MutableStateFlow<GifMaker.Result?>(null)
    val gifOnIris = MutableStateFlow<GifMaker.Result?>(null)
    val gifProgress = MutableStateFlow<Float?>(null)

    // music + beats + calls (2.3)
    val beatSync = MutableStateFlow(false)
    private var musicOn = false
    private var musicSynced = false
    private var callKey: String? = null
    val photoPreview = MutableStateFlow<Bitmap?>(null)

    /** Short messages for the snackbar. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    private var authWithToken = false
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var scanTimeout: Job? = null
    private val iconsSent = mutableSetOf<String>()
    private var lastNotifKey = ""
    private var lastNotifAt = 0L
    private var logSince = 0L
    private val pendingAcks = mutableMapOf<String, CompletableDeferred<JSONObject>>()

    // time + weather from the phone while IRIS's Wi-Fi is off
    private var lastTimeSent = 0L
    private var lastWxSent = 0L
    private var wxBusy = false
    private var saverAlerted = false

    // ------------------------------------------------------------ setup

    fun init(context: Context) {
        if (::ble.isInitialized) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("iris", Context.MODE_PRIVATE)
        appThemeId.value = prefs.getString("appTheme", "neon") ?: "neon"
        beatSync.value = prefs.getBoolean("beat_sync", false)
        ble = BleClient(appContext, scope)
        BambuWatcher.init(appContext)
        Updater.init(appContext)
        DevGate.init(appContext)
        ble.onSend = { t -> trace('→', t) }
        scope.launch {                       // automatic updates (see Updater)
            delay(20_000)
            while (true) {
                Updater.autoTick()
                delay(60_000)
            }
        }

        scope.launch { ble.lines.collect { handleLine(it) } }
        scope.launch { ble.errors.collect { if (!quietReconnect()) messages.emit(it) } }
        scope.launch {
            ble.link.collect { link ->
                when (link) {
                    BleClient.Link.Disconnected -> onDisconnected()
                    BleClient.Link.Connecting ->
                        if (stage.value != Stage.Ready) stage.value = Stage.Connecting
                    BleClient.Link.Connected -> onLinkUp()
                }
            }
        }
        loadPhotoPreview()
        // Reconnect by itself if we were connected before (app reopened, phone woke up...)
        if (wantLink && lastDevice != null && tokenFor(lastDevice!!.first) != null) scheduleReconnect(0)
    }

    fun say(text: String) {
        messages.tryEmit(text)
    }

    // ------------------------------------------------------------ preferences

    val lastDevice: Pair<String, String>?
        get() {
            val a = prefs.getString("addr", null) ?: return null
            return a to (prefs.getString("name", null) ?: "IRIS")
        }

    private var wantLink: Boolean
        get() = prefs.getBoolean("wantLink", false)
        set(v) = prefs.edit().putBoolean("wantLink", v).apply()

    private fun tokenFor(addr: String): String? = prefs.getString("token_$addr", null)

    var forwardNotifications: Boolean
        get() = prefs.getBoolean("fwdNotif", true)
        set(v) = prefs.edit().putBoolean("fwdNotif", v).apply()

    var showMessageText: Boolean
        get() = prefs.getBoolean("showText", true)
        set(v) = prefs.edit().putBoolean("showText", v).apply()

    fun isAppBlocked(pkg: String) = prefs.getStringSet("blocked", emptySet())!!.contains(pkg)

    fun setAppBlocked(pkg: String, blocked: Boolean) {
        val s = prefs.getStringSet("blocked", emptySet())!!.toMutableSet()
        if (blocked) s.add(pkg) else s.remove(pkg)
        prefs.edit().putStringSet("blocked", s).apply()
    }

    fun seenApps(): List<SeenApp> =
        prefs.getStringSet("seenApps", emptySet())!!
            .mapNotNull { e -> e.split('|', limit = 2).takeIf { it.size == 2 }?.let { SeenApp(it[0], it[1]) } }
            .sortedBy { it.label.lowercase() }

    private fun rememberApp(pkg: String, label: String) {
        val s = prefs.getStringSet("seenApps", emptySet())!!
        if (s.any { it.startsWith("$pkg|") }) return
        prefs.edit().putStringSet("seenApps", s + "$pkg|$label").apply()
    }

    fun setAppTheme(id: String) {
        appThemeId.value = id
        prefs.edit().putString("appTheme", id).apply()
    }

    // ------------------------------------------------------------ connection

    fun connect(address: String, name: String) {
        reconnectJob?.cancel()
        reconnectAttempt = 0
        ble.connect(address, name)
    }

    /** User pressed Disconnect: stop auto-reconnect and the background service. */
    fun disconnect() {
        wantLink = false
        reconnectJob?.cancel()
        ble.disconnect()
        IrisService.stop(appContext)
    }

    /** Forget this IRIS on the phone (and ask the device to forget this phone). */
    fun forgetDevice() {
        val addr = ble.deviceAddress
        val token = tokenFor(addr)
        scope.launch {
            if (token != null) ble.send(JSONObject().put("cmd", "forget_me").put("token", token).toString())
            prefs.edit().remove("token_$addr").remove("addr").remove("name").apply()
            disconnect()
        }
    }

    private fun quietReconnect() = wantLink && stage.value != Stage.Ready && reconnectAttempt > 0

    private fun onLinkUp() {
        iconsSent.clear()
        val token = tokenFor(ble.deviceAddress)
        if (token != null) {
            authWithToken = true
            stage.value = Stage.Connecting
            send(JSONObject().put("cmd", "auth").put("token", token))
        } else {
            authWithToken = false
            stage.value = Stage.NeedsPin
        }
    }

    private fun onDisconnected() {
        val wasReady = stage.value == Stage.Ready
        if (wasReady) lastDisconnect = System.currentTimeMillis()
        stage.value = Stage.Disconnected
        status.value = null
        nearby.value = emptyList()
        wifiScanning.value = false
        otaProgress.value = null
        devUnlocked.value = false
        fwProgress.value = null
        photoProgress.value = null
        iconsSent.clear()
        if (wantLink && lastDevice != null && tokenFor(lastDevice!!.first) != null) {
            if (wasReady) reconnectAttempt = 0
            scheduleReconnect(backoff())
        }
    }

    private fun backoff(): Long {
        val steps = longArrayOf(2_000, 5_000, 10_000, 20_000, 30_000, 60_000)
        return steps[minOf(reconnectAttempt, steps.size - 1)]
    }

    private fun scheduleReconnect(afterMs: Long) {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(afterMs)
            val d = lastDevice ?: return@launch
            if (!ble.isBluetoothOn || stage.value != Stage.Disconnected) return@launch
            reconnectAttempt++
            reconnects++
            ble.connect(d.first, d.second)
        }
    }

    private fun onReady(token: String?) {
        stage.value = Stage.Ready
        reconnectAttempt = 0
        wantLink = true
        val ed = prefs.edit().putString("addr", ble.deviceAddress).putString("name", ble.deviceName)
        if (token != null) ed.putString("token_${ble.deviceAddress}", token)
        ed.apply()
        IrisService.start(appContext)
        lastTimeSent = 0L                    // the first status report sends the phone's time...
        lastWxSent = 0L                      // ...and the weather, if IRIS is offline
        musicSynced = false                  // ...and whether music is playing
        irisOff.value = false
        refreshAll()
        scope.launch {                       // the Bambu monitor's printers, after the first replies
            delay(2500)
            sendBambuAll()
        }
    }

    // ------------------------------------------------------------ time + weather from the phone

    /** The phone's clock, so IRIS's clock is right even without its own Wi-Fi. */
    private fun sendTime() {
        lastTimeSent = System.currentTimeMillis()
        send(PhoneData.timeCommand())
    }

    /** Called for every status report (on connect and every 30 s). */
    private fun keepPhoneDataFresh(s: DeviceStatus) {
        if (!firmwareAtLeast(s.firmware, 2, 2)) return      // older IRIS firmware doesn't know these
        if (!musicSynced && firmwareAtLeast(s.firmware, 2, 3)) {
            musicSynced = true
            if (musicOn) send(cmd("music").put("on", true))
        }
        val now = System.currentTimeMillis()
        if (now - lastTimeSent > 30 * 60_000L) sendTime()
        // IRIS can't get the weather itself: look it up on the phone every 15 minutes
        if (!s.online && !wxBusy && now - lastWxSent > 15 * 60_000L) {
            wxBusy = true
            lastWxSent = now
            scope.launch {
                delay(1_500)                                   // let IRIS's settings (manual city) arrive first
                val city = settings.value?.city.orEmpty()
                val wx = withContext(Dispatchers.IO) { PhoneData.weatherCommand(city) }
                wxBusy = false
                if (wx == null) {
                    lastWxSent = now - 10 * 60_000L          // no internet on the phone: try again in ~5 min
                } else if (stage.value == Stage.Ready) {
                    ble.send(wx.toString())
                    delay(500)
                    refreshInfo()
                }
            }
        }
    }

    private fun firmwareAtLeast(fw: String, major: Int, minor: Int): Boolean {
        val p = fw.split('.').map { it.toIntOrNull() ?: 0 }
        val ma = p.getOrElse(0) { 0 }
        val mi = p.getOrElse(1) { 0 }
        return ma > major || (ma == major && mi >= minor)
    }

    // ------------------------------------------------------------ incoming

    // ------------------------------------------------------------ developer traffic monitor

    /** Every message to and from IRIS, kept only while the developer area is unlocked. */
    val traffic = MutableStateFlow<List<String>>(emptyList())
    @Volatile var msgsIn = 0
    @Volatile var msgsOut = 0
    @Volatile var reconnects = 0
    @Volatile var lastDisconnect = 0L

    private fun trace(dir: Char, text: String) {
        if (dir == '→') msgsOut++ else msgsIn++
        if (!devUnlocked.value) return
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        traffic.value = (traffic.value + "$t $dir ${text.take(400)}").takeLast(150)
    }

    /** Developer console: send a raw JSON command. */
    fun devRaw(json: String): Boolean {
        val o = try { JSONObject(json) } catch (e: Exception) { return false }
        if (!o.has("cmd")) return false
        DevGate.log("Raw command: ${o.optString("cmd")}")
        send(o)
        return true
    }

    private fun handleLine(line: String) {
        trace('←', line)
        val o = try {
            JSONObject(line)
        } catch (e: Exception) {
            return
        }
        when (o.optString("type")) {
            "auth" -> {
                if (o.optBoolean("ok")) {
                    onReady(o.optString("token").takeIf { it.length == 32 })
                    if (!authWithToken) say(o.optString("msg"))
                } else if (authWithToken) {
                    // The device no longer knows this phone: pair again with the code
                    prefs.edit().remove("token_${ble.deviceAddress}").apply()
                    authWithToken = false
                    stage.value = Stage.NeedsPin
                    say("Please pair again with the code on IRIS")
                } else {
                    say(o.optString("msg", "Wrong code"))
                }
            }
            "status" -> {
                val s = DeviceStatus.from(o)
                val before = status.value
                status.value = s
                if (s.ota != "downloading") otaProgress.value = null
                if (before != null && !s.online && (before.online || (s.wifiOff && !before.wifiOff))) lastWxSent = 0L   // IRIS just went offline
                keepPhoneDataFresh(s)
            }
            "focus" -> onFocusEvent(o.optString("event"), o.optInt("min"))
            "power" -> when (o.optString("state")) {
                "off" -> {
                    irisOff.value = true
                    say("IRIS switched off. Hold its BOOT button to switch it on.")
                }
                "restart" -> say("IRIS is restarting...")
                "reset" -> say("IRIS was reset to factory settings. Pair it again with the code on its screen.")
            }
            "battery_saver" -> {
                val on = o.optBoolean("on")
                val pct = o.optInt("pct", -1)
                if (on && !saverAlerted) {
                    saverAlerted = true
                    IrisService.alert(
                        appContext, "IRIS battery low" + (if (pct >= 0) " ($pct%)" else ""),
                        "Battery saver is on: dimmer screen, shorter screen timeout, Wi-Fi off. Charge IRIS to switch it back.",
                    )
                    say("IRIS battery low - battery saver on")
                } else if (!on && saverAlerted) {
                    saverAlerted = false
                    IrisService.clearAlert(appContext)
                    say("IRIS battery saver off")
                }
                refreshStatus()
            }
            "settings" -> settings.value = DeviceSettings.from(o)
            "info" -> info.value = DeviceInfo.from(o)
            "themes" -> {
                val arr = o.optJSONArray("themes") ?: JSONArray()
                themes.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let {
                        EyeTheme(it.optInt("id"), it.optString("name"), it.optString("desc"), strings(it.optJSONArray("expr")))
                    }
                }
            }
            "list" -> saved.value = strings(o.optJSONArray("networks"))
            "scan" -> {
                val arr = o.optJSONArray("networks") ?: JSONArray()
                nearby.value = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { WifiNet(it.optString("ssid"), it.optInt("rssi", -100), it.optBoolean("secure", true)) }
                }
                wifiScanning.value = false
                scanTimeout?.cancel()
            }
            "ota_progress" -> otaProgress.value = o.optInt("pct")
            "dev_login" -> {
                devUnlocked.value = o.optBoolean("ok")
                DevGate.onLoginResult(devUnlocked.value)
                if (!devUnlocked.value) traffic.value = emptyList()
                say(o.optString("msg"))
                if (devUnlocked.value) {
                    send(JSONObject().put("cmd", "dev_status"))
                    send(JSONObject().put("cmd", "expressions"))
                }
            }
            "dev_status" -> devStatus.value = o
            "expressions" -> expressions.value = ExpressionCatalog(
                strings(o.optJSONArray("names")),
                (o.optJSONArray("themes") ?: JSONArray()).let { a -> (0 until a.length()).map { a.optInt(it) } },
                strings(o.optJSONArray("themeNames")),
            )
            "log" -> {
                val arr = o.optJSONArray("lines") ?: JSONArray()
                val add = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { "[" + String.format("%.1f", it.optLong("t") / 1000.0) + "] " + it.optString("m") }
                }
                logSince = o.optLong("last", logSince)
                if (add.isNotEmpty()) logs.value = (logs.value + add).takeLast(400)
            }
            "ack" -> {
                pendingAcks.remove(o.optString("cmd"))?.complete(o)
                val cmd = o.optString("cmd")
                if (cmd != "fw_begin" && cmd != "fw_end" && !cmd.startsWith("photo_")) o.optString("msg").takeIf { it.isNotEmpty() }?.let { say(it) }
            }
            "error" -> {
                val msg = o.optString("msg")
                if (msg.contains("Developer login")) devUnlocked.value = false
                if (msg.isNotEmpty()) say(msg)
            }
        }
    }

    private fun strings(arr: JSONArray?): List<String> =
        if (arr == null) emptyList() else (0 until arr.length()).map { arr.optString(it) }

    // ------------------------------------------------------------ commands

    private fun send(json: JSONObject) {
        scope.launch {
            if (!ble.send(json.toString()) && stage.value == Stage.Ready) say("Couldn't reach IRIS. Is it still connected?")
        }
    }

    private fun cmd(name: String) = JSONObject().put("cmd", name)

    fun refreshAll() {
        send(cmd("status")); send(cmd("get_settings")); send(cmd("info")); send(cmd("themes")); send(cmd("list"))
    }

    fun refreshStatus() = send(cmd("status"))
    fun refreshInfo() = send(cmd("info"))
    fun refreshSaved() = send(cmd("list"))
    fun sendPin(pin: String) = send(cmd("auth").put("pin", pin))
    fun next() = send(cmd("next"))

    fun greet() = send(cmd("greet"))
    fun checkForUpdate() = send(cmd("ota"))
    fun connectNetwork(ssid: String) = send(cmd("connect").put("ssid", ssid))
    fun removeNetwork(ssid: String) = send(cmd("delete").put("ssid", ssid))
    fun addNetwork(ssid: String, pass: String) = send(cmd("add").put("ssid", ssid).put("pass", pass))

    /** Change one or more device settings, e.g. set("brightness", 180). */
    fun set(key: String, value: Any) {
        // update the screen immediately, the device confirms with a "settings" message
        settings.value?.let { s ->
            settings.value = when (key) {
                "brightness" -> s.copy(brightness = value as Int)
                "labels" -> s.copy(labels = value as Boolean)
                "auto" -> s.copy(auto = value as Boolean)
                "shake" -> s.copy(shake = value as Boolean)
                "sens" -> s.copy(sens = value as Int)
                "shakeRandom" -> s.copy(shakeRandom = value as Boolean)
                "name" -> s.copy(name = value as String)
                "screenTimeout" -> s.copy(screenTimeout = value as Int)
                "clockAfter" -> s.copy(clockAfter = value as Int)
                "eyeTheme" -> s.copy(eyeTheme = value as Int)
                "notifyOn" -> s.copy(notifyOn = value as Boolean)
                "notifySecs" -> s.copy(notifySecs = value as Int)
                "city" -> s.copy(city = value as String)
                "clockStyle" -> s.copy(clockStyle = value as Int)
                "aodOn" -> s.copy(aodOn = value as Boolean)
                "aodMode" -> s.copy(aodMode = value as Int)
                "aodExpr" -> s.copy(aodExpr = value as String)
                "aodEvery" -> s.copy(aodEvery = value as Int)
                "aodDim" -> s.copy(aodDim = value as Boolean)
                "wifiOn" -> s.copy(wifiOn = value as Boolean)
                "navDir" -> s.copy(navDir = value as Int)
                "battRing" -> s.copy(battRing = value as Int)
                else -> s
            }
        }
        send(cmd("set").put(key, value))
        if (key == "city" || key == "name") scope.launch { delay(1500); refreshInfo() }
        if (key == "city") lastWxSent = 0L          // look the new city up on the phone too
        if (key == "wifiOn") scope.launch { delay(800); refreshStatus() }
    }

    fun scanWifi() {
        wifiScanning.value = true
        send(cmd("scan"))
        scanTimeout?.cancel()
        scanTimeout = scope.launch {
            delay(15_000)
            if (wifiScanning.value) {
                wifiScanning.value = false
                say("IRIS didn't answer the scan. Try again.")
            }
        }
    }

    // ------------------------------------------------------------ developer

    fun devLogin(user: String, pass: String) = send(cmd("dev_login").put("user", user).put("pass", pass))
    fun devLogout() {
        send(cmd("dev_logout"))
        devUnlocked.value = false
        devStatus.value = null
        traffic.value = emptyList()
    }
    fun devRefresh() = send(cmd("dev_status"))
    fun devShowExpression(i: Int) = send(cmd("expr").put("index", i))
    fun devReboot() = send(cmd("reboot"))
    fun devPollLog() = send(cmd("log").put("since", logSince))
    fun devClearLog() {
        logs.value = emptyList()
    }

    private suspend fun awaitAck(name: String, json: JSONObject, timeoutMs: Long): JSONObject? {
        val d = CompletableDeferred<JSONObject>()
        pendingAcks[name] = d
        if (!ble.send(json.toString())) {
            pendingAcks.remove(name)
            return null
        }
        return withTimeoutOrNull(timeoutMs) { d.await() }.also { pendingAcks.remove(name) }
    }

    /** Upload a firmware .bin over Bluetooth (developer). */
    fun uploadFirmware(bytes: ByteArray) {
        scope.launch {
            if (!ble.supportsFirmwareUpload) {
                say("This IRIS firmware can't receive uploads over Bluetooth")
                return@launch
            }
            if (bytes.size < 1024 || bytes[0] != 0xE9.toByte()) {
                say("That isn't an ESP32 firmware file (.ino.bin)")
                return@launch
            }
            fwProgress.value = 0f
            val md5 = withContext(Dispatchers.Default) {
                MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
            }
            val begin = awaitAck("fw_begin", cmd("fw_begin").put("size", bytes.size).put("md5", md5), 15_000)
            if (begin == null || !begin.optBoolean("ok")) {
                fwProgress.value = null
                say(begin?.optString("msg") ?: "IRIS didn't answer")
                return@launch
            }
            ble.setHighSpeed(true)
            delay(300)
            val chunk = ble.chunkSize
            var off = 0
            while (off < bytes.size) {
                val end = minOf(off + chunk, bytes.size)
                if (!ble.sendFirmware(bytes.copyOfRange(off, end))) {
                    ble.setHighSpeed(false)
                    fwProgress.value = null
                    send(cmd("fw_abort"))
                    say("Upload interrupted - try again")
                    return@launch
                }
                off = end
                fwProgress.value = off.toFloat() / bytes.size
            }
            ble.setHighSpeed(false)
            val done = awaitAck("fw_end", cmd("fw_end"), 30_000)
            fwProgress.value = null
            say(done?.optString("msg") ?: "No answer after upload")
        }
    }

    // ------------------------------------------------------------ photo

    private const val PHOTO_SIZE = 240

    /** Crop the picked image to a square, shrink to 240x240 and send it to IRIS. */
    fun uploadPhoto(uri: Uri) {
        scope.launch {
            if (stage.value != Stage.Ready) {
                say("Connect to IRIS first")
                return@launch
            }
            if (!ble.supportsFirmwareUpload) {
                say("Update IRIS's firmware to use photos")
                return@launch
            }
            val bmp = withContext(Dispatchers.Default) { loadSquare(uri) }
            if (bmp == null) {
                say("Couldn't open that picture")
                return@launch
            }
            val bytes = withContext(Dispatchers.Default) { toRgb565(bmp) }
            photoProgress.value = 0f
            val begin = awaitAck("photo_begin", cmd("photo_begin").put("size", bytes.size), 10_000)
            if (begin == null || !begin.optBoolean("ok")) {
                photoProgress.value = null
                say(begin?.optString("msg") ?: "IRIS didn't answer")
                return@launch
            }
            ble.setHighSpeed(true)
            delay(300)
            val chunk = ble.chunkSize
            var off = 0
            while (off < bytes.size) {
                val end = minOf(off + chunk, bytes.size)
                if (!ble.sendFirmware(bytes.copyOfRange(off, end))) {
                    ble.setHighSpeed(false)
                    photoProgress.value = null
                    send(cmd("photo_abort"))
                    say("Photo transfer interrupted - try again")
                    return@launch
                }
                off = end
                photoProgress.value = off.toFloat() / bytes.size
            }
            ble.setHighSpeed(false)
            val done = awaitAck("photo_end", cmd("photo_end"), 15_000)
            photoProgress.value = null
            if (done?.optBoolean("ok") == true) {
                savePhotoPreview(bmp)
                photoPreview.value = bmp
            }
            say(done?.optString("msg") ?: "No answer from IRIS")
        }
    }

    // ------------------------------------------------------------ GIF (2.3)

    /** Read and convert a GIF on the phone; the preview appears in Settings -> My GIF. */
    /** "Converting video... 40%" while a video is being turned into an animation. */
    val gifWork = MutableStateFlow<String?>(null)

    fun prepareGif(uri: Uri) {
        scope.launch {
            gifBusy.value = true
            gifPrepared.value = null
            val isVideo = appContext.contentResolver.getType(uri)?.startsWith("video/") == true
            gifWork.value = if (isVideo) "Converting the video..." else "Getting the GIF ready..."
            val r = withContext(Dispatchers.Default) {
                try {
                    if (isVideo) {
                        GifMaker.fromVideo(appContext, uri) { p -> gifWork.value = "Converting the video... ${(p * 100).toInt()}%" }
                    } else {
                        val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                            val b = input.readBytes()
                            if (b.size > 20_000_000) null else b
                        }
                        bytes?.let { GifMaker.make(it) }
                    }
                } catch (e: Exception) {
                    null
                } catch (e: OutOfMemoryError) {
                    null
                }
            }
            gifBusy.value = false
            gifWork.value = null
            if (r == null) say(if (isVideo) "Couldn't convert that video - try a shorter one" else "Couldn't read that GIF - try a smaller one")
            else gifPrepared.value = r
        }
    }

    fun sendPreparedGif() {
        val r = gifPrepared.value ?: return
        scope.launch {
            if (stage.value != Stage.Ready) {
                say("Connect to IRIS first")
                return@launch
            }
            if (!firmwareAtLeast(status.value?.firmware.orEmpty(), 2, 3)) {
                say("Update IRIS to 2.3 to use GIFs")
                return@launch
            }
            val bytes = r.file
            gifProgress.value = 0f
            val begin = awaitAck("gif_begin", cmd("gif_begin").put("size", bytes.size), 10_000)
            if (begin == null || !begin.optBoolean("ok")) {
                gifProgress.value = null
                say(begin?.optString("msg") ?: "IRIS didn't answer")
                return@launch
            }
            ble.setHighSpeed(true)
            delay(300)
            val chunk = ble.chunkSize
            var off = 0
            while (off < bytes.size) {
                val end = minOf(off + chunk, bytes.size)
                if (!ble.sendFirmware(bytes.copyOfRange(off, end))) {
                    ble.setHighSpeed(false)
                    gifProgress.value = null
                    send(cmd("gif_abort"))
                    say("GIF transfer interrupted - try again")
                    return@launch
                }
                off = end
                gifProgress.value = off.toFloat() / bytes.size
            }
            ble.setHighSpeed(false)
            val done = awaitAck("gif_end", cmd("gif_end"), 30_000)
            gifProgress.value = null
            if (done?.optBoolean("ok") == true) {
                gifOnIris.value = r
                gifPrepared.value = null
            }
            say(done?.optString("msg") ?: "No answer from IRIS")
        }
    }

    fun deleteGif() {
        send(cmd("gif_delete"))
        gifOnIris.value = null
    }

    // ------------------------------------------------------------ music, beats, calls (2.3)

    /** Tour: a pretend call on IRIS for a few seconds. */
    fun demoCall() {
        if (stage.value != Stage.Ready || !firmwareAtLeast(status.value?.firmware.orEmpty(), 2, 3)) return say("Connect to IRIS (2.3 or newer) first")
        send(cmd("call").put("from", "IRIS tour").put("app", "Phone"))
        scope.launch {
            delay(7000)
            send(cmd("call_end"))
        }
    }

    /** Tour: headphones on for 10 seconds. */
    fun demoMusic() {
        if (stage.value != Stage.Ready || !firmwareAtLeast(status.value?.firmware.orEmpty(), 2, 3)) return say("Connect to IRIS (2.3 or newer) first")
        send(cmd("music").put("on", true))
        say("Look at IRIS 🎧")
        scope.launch {
            delay(10_000)
            if (!musicOn) send(cmd("music").put("on", false))
        }
    }

    fun setBeatSync(on: Boolean) {
        prefs.edit().putBoolean("beat_sync", on).apply()
        beatSync.value = on
        MusicWatcher.refresh()
    }

    /** From MusicWatcher: music started / stopped on the phone. */
    fun onMusic(on: Boolean) {
        musicOn = on
        val fw = status.value?.firmware.orEmpty()
        if (stage.value == Stage.Ready && firmwareAtLeast(fw, 2, 3)) send(cmd("music").put("on", on))
    }

    /** From MusicWatcher: one beat. Sent quietly (no error messages). */
    fun sendBeat() {
        if (stage.value != Stage.Ready || !musicSynced) return
        scope.launch { ble.send(cmd("beat").toString()) }
    }

    /** From the notification listener: a phone or app call is ringing. */
    fun onIncomingCall(key: String, from: String, app: String) {
        if (!forwardNotifications || stage.value != Stage.Ready) return
        if (!firmwareAtLeast(status.value?.firmware.orEmpty(), 2, 3)) return
        if (callKey == key) return
        callKey = key
        send(cmd("call").put("from", plain(from).take(30)).put("app", plain(app).take(24)))
    }

    fun onCallEnded(key: String) {
        if (key != callKey) return
        callKey = null
        if (stage.value == Stage.Ready) scope.launch { ble.send(cmd("call_end").toString()) }
    }

    private fun onFocusEvent(event: String, minutes: Int) {
        when (event) {
            "start" -> say("Focus timer started: $minutes minutes")
            "break" -> IrisService.alert(appContext, "Break time!", "Take 5 minutes. IRIS will tell you when to get back to it.", 9)
            "resume" -> IrisService.alert(appContext, "Back to focus", "Break's over - IRIS is counting again.", 9)
            "done" -> IrisService.alert(appContext, "Focus session done", "$minutes minutes of focus. Nice work!", 9)
            "stopped" -> say("Focus timer stopped")
        }
    }

    // ------------------------------------------------------------ power (2.3)

    /** True after IRIS said it's switching off (until it connects again). */
    val irisOff = MutableStateFlow(false)

    fun restartIris() = send(cmd("restart"))
    fun powerOffIris() = send(cmd("power_off"))
    fun factoryResetIris() = send(cmd("factory_reset"))

    // ------------------------------------------------------------ Bambu monitor (2.3)

    private fun bambuReady() = stage.value == Stage.Ready && firmwareAtLeast(status.value?.firmware.orEmpty(), 2, 3)
    private val bambuSent = mutableMapOf<Int, String>()
    private val bambuSentAt = mutableMapOf<Int, Long>()
    private val pictureLock = kotlinx.coroutines.sync.Mutex()

    /** Names, statuses and pictures of all printers (on connect and when the list changes). */
    fun sendBambuAll() {
        if (!bambuReady()) return
        val names = org.json.JSONArray()
        BambuWatcher.printers.value.forEach { names.put(it.name.take(24)) }
        bambuSent.clear()
        bambuSentAt.clear()
        scope.launch {
            ble.send(cmd("bambu_list").put("printers", names).toString())
            BambuWatcher.statuses.value.forEach { (i, st) -> sendBambuStatus(i, st) }
            BambuWatcher.pictures.value.forEach { (i, b) -> sendBambuPicture(i, b) }
        }
    }

    /** Sent quietly when something visible changed, and at least every 30 s while it's printing. */
    fun sendBambuStatus(i: Int, st: BambuStatus) {
        if (!bambuReady()) return
        val j = st.forIris(i).toString()
        val now = System.currentTimeMillis()
        if (bambuSent[i] == j && now - (bambuSentAt[i] ?: 0L) < 30_000) return
        bambuSent[i] = j
        bambuSentAt[i] = now
        scope.launch { ble.send(j) }
    }

    fun sendBambuAlert(i: Int, kind: String) {
        if (!bambuReady()) return
        scope.launch { ble.send(cmd("bambu_alert").put("i", i).put("kind", kind).toString()) }
    }

    fun clearBambuPicture(i: Int) {
        if (!bambuReady()) return
        scope.launch { ble.send(cmd("bambu_img_clear").put("i", i).toString()) }
    }

    /** The job's preview picture: 96 x 96 RGB565 on the upload channel, in the background. */
    fun sendBambuPicture(i: Int, b: android.graphics.Bitmap) {
        if (!bambuReady() || !ble.supportsFirmwareUpload) return
        scope.launch {
            pictureLock.lock()
            try {
                // never at the same time as a photo, GIF or firmware upload
                var waited = 0
                while ((photoProgress.value != null || gifProgress.value != null || fwProgress.value != null) && waited < 120) {
                    delay(1000); waited++
                }
                if (!bambuReady()) return@launch
                val bytes = withContext(Dispatchers.Default) { BambuWatcher.rgb565(b) }
                val begin = awaitAck("bambu_img_begin", cmd("bambu_img_begin").put("i", i).put("size", bytes.size), 8_000)
                if (begin?.optBoolean("ok") != true) return@launch
                val chunk = ble.chunkSize
                var off = 0
                while (off < bytes.size) {
                    val end = minOf(off + chunk, bytes.size)
                    if (!ble.sendFirmware(bytes.copyOfRange(off, end))) return@launch
                    off = end
                }
                awaitAck("bambu_img_end", cmd("bambu_img_end"), 8_000)
            } finally {
                pictureLock.unlock()
            }
        }
    }

    fun deletePhoto() {
        send(cmd("photo_delete"))
        photoPreview.value = null
        File(appContext.filesDir, "photo_preview.png").delete()
    }

    private fun loadSquare(uri: Uri): Bitmap? = try {
        val src: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also applies the photo's rotation (EXIF)
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(appContext.contentResolver, uri)) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val shortSide = minOf(info.size.width, info.size.height)
                if (shortSide > 1200) dec.setTargetSampleSize(shortSide / 600)
            }
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val raw = appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: throw IllegalStateException("decode failed")
            val rot = appContext.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            if (rot == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot) }, true)
        }
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = Bitmap.createBitmap(PHOTO_SIZE, PHOTO_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.BLACK)              // transparent parts -> black
        canvas.drawBitmap(square, null, Rect(0, 0, PHOTO_SIZE, PHOTO_SIZE), Paint(Paint.FILTER_BITMAP_FLAG))
        out
    } catch (e: Exception) {
        null
    }

    // RGB565, low byte first - the format the ESP32 draws directly
    private fun toRgb565(bmp: Bitmap): ByteArray {
        val px = IntArray(PHOTO_SIZE * PHOTO_SIZE)
        bmp.getPixels(px, 0, PHOTO_SIZE, 0, 0, PHOTO_SIZE, PHOTO_SIZE)
        val out = ByteArray(px.size * 2)
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val v = ((r and 0xF8) shl 8) or ((g and 0xFC) shl 3) or (b shr 3)
            out[i * 2] = (v and 0xFF).toByte()
            out[i * 2 + 1] = (v shr 8).toByte()
        }
        return out
    }

    private fun savePhotoPreview(bmp: Bitmap) {
        try {
            File(appContext.filesDir, "photo_preview.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) {
        }
    }

    private fun loadPhotoPreview() {
        val f = File(appContext.filesDir, "photo_preview.png")
        if (f.exists()) photoPreview.value = BitmapFactory.decodeFile(f.absolutePath)
    }

    // ------------------------------------------------------------ phone notifications

    /** Called by IrisNotificationListener for every new phone notification. */
    fun onPhoneNotification(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == appContext.packageName) return
        val n = sbn.notification ?: return
        if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        when (n.category) {
            Notification.CATEGORY_CALL,                                    // calls get their own screen (2.3)
            Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_SERVICE, Notification.CATEGORY_SYSTEM -> return
        }
        val label = appLabel(pkg)
        rememberApp(pkg, label)
        if (!forwardNotifications || isAppBlocked(pkg) || stage.value != Stage.Ready) return

        val ex = n.extras
        val rawTitle = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty()
        val rawText = (ex.getCharSequence(Notification.EXTRA_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        val firstLine = rawText.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        if (rawTitle.isBlank() && firstLine.isBlank()) return

        val title = plain(rawTitle).take(40)
        var text = if (showMessageText) plain(firstLine).take(80) else "New notification"
        if (text.isBlank() && firstLine.isNotBlank()) text = "New message"   // e.g. only emoji / other scripts

        val key = "$pkg|$title|$text"
        val now = System.currentTimeMillis()
        if (key == lastNotifKey && now - lastNotifAt < 3000) return   // apps often post duplicates
        lastNotifKey = key
        lastNotifAt = now

        sendNotification(pkg, plain(label).take(24), title, text)
    }

    /** Send a sample notification (Settings -> Test). */
    fun sendTestNotification() {
        sendNotification(appContext.packageName, "IRIS", "Hello from IRIS", "This is how notifications look")
    }

    private fun sendNotification(pkg: String, app: String, title: String, text: String) {
        scope.launch {
            var color = 0
            if (pkg !in iconsSent) {
                val icon = withContext(Dispatchers.Default) { iconRgb565(pkg) }
                if (icon != null) {
                    color = icon.second
                    val b64 = Base64.encodeToString(icon.first, Base64.NO_WRAP)
                    val parts = b64.chunked(320)
                    for ((i, p) in parts.withIndex()) {
                        ble.send(cmd("icon").put("pkg", pkg).put("i", i).put("n", parts.size).put("d", p).toString())
                    }
                    iconsSent.add(pkg)
                    accentCache[pkg] = color
                }
            } else {
                color = accentCache[pkg] ?: 0
            }
            ble.send(cmd("notify").put("pkg", pkg).put("app", app).put("title", title).put("text", text).put("color", color).toString())
        }
    }

    private val accentCache = mutableMapOf<String, Int>()

    private fun appLabel(pkg: String): String = try {
        val pm = appContext.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    /** App icon as 48x48 RGB565 (little-endian) on black, plus an accent colour (RGB565). */
    private fun iconRgb565(pkg: String): Pair<ByteArray, Int>? = try {
        val size = 48
        val drawable = appContext.packageManager.getApplicationIcon(pkg)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bmp))
        val px = IntArray(size * size)
        bmp.getPixels(px, 0, size, 0, 0, size, size)
        val out = ByteArray(size * size * 2)
        var rs = 0L
        var gs = 0L
        var bs = 0L
        var count = 0
        for (i in px.indices) {
            val p = px[i]
            val a = (p ushr 24) and 0xFF
            val r = ((p shr 16) and 0xFF) * a / 255
            val g = ((p shr 8) and 0xFF) * a / 255
            val b = (p and 0xFF) * a / 255
            val v = ((r and 0xF8) shl 8) or ((g and 0xFC) shl 3) or (b shr 3)
            out[i * 2] = (v and 0xFF).toByte()
            out[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            val mx = maxOf(r, g, b)
            val mn = minOf(r, g, b)
            if (a > 200 && mx > 60 && mx - mn > 40) {      // colourful pixels only
                rs += r; gs += g; bs += b; count++
            }
        }
        bmp.recycle()
        val accent = if (count > 20) {
            val r = (rs / count).toInt()
            val g = (gs / count).toInt()
            val b = (bs / count).toInt()
            ((r and 0xF8) shl 8) or ((g and 0xFC) shl 3) or (b shr 3)
        } else 0
        out to accent
    } catch (e: Exception) {
        null
    }

    /** Plain ASCII for the device's font: accents removed, emoji/other scripts dropped. */
    private fun plain(s: String): String {
        val noAccents = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return noAccents.map { c -> if (c.code in 32..126) c else ' ' }.joinToString("")
            .replace(Regex("\\s+"), " ").trim()
    }
}
