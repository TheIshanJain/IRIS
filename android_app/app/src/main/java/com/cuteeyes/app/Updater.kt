package com.cuteeyes.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Updates for both halves of IRIS, from your GitHub repository's Releases:
 *
 *   app ...... release "android-app": IRIS.apk + app-version.json   (Build Android app workflow)
 *   IRIS ..... latest release: manifest.json + firmware.bin           (Publish firmware update workflow)
 *
 * The app is installed with Android's installer (Android always asks you to confirm).
 * IRIS's firmware is sent over Bluetooth, so IRIS doesn't need Wi-Fi for it.
 * "Update automatically": checks every 6 hours; new IRIS firmware is sent by itself when
 * IRIS is connected and has enough battery; a new app version waits for one tap.
 */
object Updater {
    data class AppInfo(val code: Int, val name: String)
    data class FwInfo(val version: String, val url: String, val md5: String, val notes: String)

    val appLatest = MutableStateFlow<AppInfo?>(null)
    val fwLatest = MutableStateFlow<FwInfo?>(null)
    val checking = MutableStateFlow(false)
    val lastCheck = MutableStateFlow(0L)
    val problem = MutableStateFlow<String?>(null)
    val appDownload = MutableStateFlow<Float?>(null)
    val fwDownload = MutableStateFlow<Float?>(null)
    val auto = MutableStateFlow(false)

    private const val ACTION_INSTALL = "com.cuteeyes.app.INSTALL_STATUS"
    private lateinit var ctx: Context
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val repo: String get() = BuildConfig.UPDATE_REPO
    val configured: Boolean get() = repo.contains('/')
    val appVersion: String get() = BuildConfig.VERSION_NAME
    val appCode: Int get() = BuildConfig.VERSION_CODE

    fun init(context: Context) {
        if (::ctx.isInitialized) return
        ctx = context.applicationContext
        prefs = ctx.getSharedPreferences("updates", Context.MODE_PRIVATE)
        auto.value = prefs.getBoolean("auto", true)
        lastCheck.value = prefs.getLong("last", 0L)
        val filter = IntentFilter(ACTION_INSTALL)
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(installReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") ctx.registerReceiver(installReceiver, filter)
    }

    fun setAuto(on: Boolean) {
        auto.value = on
        prefs.edit().putBoolean("auto", on).apply()
    }

    fun appUpdateAvailable(): Boolean = (appLatest.value?.code ?: 0) > appCode
    fun fwUpdateAvailable(current: String?): Boolean {
        val l = fwLatest.value ?: return false
        if (current.isNullOrBlank() || current == "?") return false
        return newer(l.version, current)
    }

    /** 2.3.1 > 2.3.0 */
    fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    fun checkNow() {
        scope.launch { check() }
    }

    private suspend fun check(): Boolean {
        if (!configured) {
            problem.value = "Updates come from your GitHub repo; this build doesn't know it (build it with GitHub Actions)."
            return false
        }
        checking.value = true
        problem.value = null
        var ok = true
        try {
            val a = JSONObject(getText("https://github.com/$repo/releases/download/android-app/app-version.json"))
            appLatest.value = AppInfo(a.optInt("versionCode"), a.optString("versionName"))
        } catch (e: Exception) {
            ok = false
            problem.value = "Couldn't read the app's latest version" + hint(e)
        }
        try {
            val f = JSONObject(getText("https://github.com/$repo/releases/latest/download/manifest.json"))
            fwLatest.value = FwInfo(f.optString("version"), f.optString("url"), f.optString("md5"), f.optString("notes"))
        } catch (e: Exception) {
            if (ok) problem.value = "No IRIS firmware release found yet" + hint(e)
            ok = false
        }
        val now = System.currentTimeMillis()
        lastCheck.value = now
        prefs.edit().putLong("last", now).apply()
        checking.value = false
        return ok
    }

    private fun hint(e: Exception): String = when {
        e is java.io.FileNotFoundException -> " (not published yet, or the repo is private)."
        e is java.net.UnknownHostException -> " (no internet)."
        else -> "."
    }

    /** Called every minute by the app: does the automatic part. */
    fun autoTick() {
        if (!::ctx.isInitialized || !auto.value || !configured) return
        scope.launch {
            if (System.currentTimeMillis() - lastCheck.value > 6 * 3600_000L) check()
            val st = Iris.status.value ?: return@launch
            if (Iris.stage.value != Stage.Ready || Iris.fwProgress.value != null || fwDownload.value != null) return@launch
            val batteryOk = st.batteryState == "charging" || st.batteryState == "full" || st.batteryState == "none" || st.battery >= 40
            if (fwUpdateAvailable(st.firmware) && batteryOk && prefs.getString("fwTried", "") != fwLatest.value?.version) {
                prefs.edit().putString("fwTried", fwLatest.value?.version).apply()   // one automatic try per version
                withContext(Dispatchers.Main) { Iris.say("Updating IRIS to v${fwLatest.value?.version} in the background...") }
                updateIris()
            }
            if (appUpdateAvailable() && prefs.getInt("appNotified", 0) != appLatest.value?.code) {
                prefs.edit().putInt("appNotified", appLatest.value?.code ?: 0).apply()
                withContext(Dispatchers.Main) {
                    IrisService.alert(ctx, "IRIS app update ready", "Version ${appLatest.value?.name}: open IRIS → Settings → About to install.", 30)
                }
            }
        }
    }

    // ------------------------------------------------------------------ IRIS firmware

    fun updateIris() {
        val f = fwLatest.value ?: return
        scope.launch {
            try {
                fwDownload.value = 0f
                val bytes = getBytes(f.url) { fwDownload.value = it }
                fwDownload.value = null
                val md5 = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
                if (f.md5.isNotBlank() && !md5.equals(f.md5, true)) {
                    withContext(Dispatchers.Main) { Iris.say("The firmware download was damaged - try again") }
                    return@launch
                }
                withContext(Dispatchers.Main) { Iris.uploadFirmware(bytes) }
            } catch (e: Exception) {
                fwDownload.value = null
                withContext(Dispatchers.Main) { Iris.say("Couldn't download the firmware" + hint(e)) }
            }
        }
    }

    // ------------------------------------------------------------------ the app itself

    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(c: Context) {
        c.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun updateApp() {
        if (!canInstall()) {
            Iris.say("Allow IRIS to install updates first")
            openInstallPermission(ctx)
            return
        }
        scope.launch {
            try {
                appDownload.value = 0f
                val bytes = getBytes("https://github.com/$repo/releases/download/android-app/IRIS.apk") { appDownload.value = it }
                val file = File(ctx.cacheDir, "IRIS-update.apk")
                file.writeBytes(bytes)
                appDownload.value = null
                install(file)
            } catch (e: Exception) {
                appDownload.value = null
                withContext(Dispatchers.Main) { Iris.say("Couldn't download the app update" + hint(e)) }
            }
        }
    }

    private fun install(file: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("IRIS.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(ctx, id, Intent(ACTION_INSTALL).setPackage(ctx.packageName), flags)
            s.commit(pending.intentSender)
        }
    }

    private val installReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (confirm != null) c.startActivity(confirm)
                }
                PackageInstaller.STATUS_SUCCESS -> Iris.say("App updated")
                else -> {
                    val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    if (msg != null) Iris.say("Install didn't finish: $msg")
                }
            }
        }
    }

    // ------------------------------------------------------------------ downloads

    private fun open(url: String): HttpURLConnection {
        var u = url
        repeat(5) {                                      // GitHub redirects to its file servers
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "IRIS-app")
            val code = c.responseCode
            if (code in 300..399) {
                u = c.getHeaderField("Location") ?: throw java.io.IOException("bad redirect")
                c.disconnect()
            } else {
                if (code == 404) throw java.io.FileNotFoundException(u)
                if (code >= 400) throw java.io.IOException("HTTP $code")
                return c
            }
        }
        throw java.io.IOException("too many redirects")
    }

    private fun getText(url: String): String = open(url).let { c -> c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }.also { c.disconnect() } }

    private fun getBytes(url: String, progress: (Float) -> Unit): ByteArray {
        val c = open(url)
        val total = c.contentLengthLong
        val out = java.io.ByteArrayOutputStream()
        c.inputStream.use { inp ->
            val buf = ByteArray(32 * 1024)
            var got = 0L
            while (true) {
                val n = inp.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                got += n
                if (total > 0) progress(got.toFloat() / total)
            }
        }
        c.disconnect()
        return out.toByteArray()
    }
}
