package com.cuteeyes.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The locks in front of the developer area:
 *   1. a quiet, easy-to-miss entry at the bottom of About
 *   2. this phone's own screen lock (fingerprint / face / PIN), every visit
 *   3. IRIS's developer login (checked by IRIS itself, never stored on the phone)
 *   4. wrong logins lock the area for longer and longer (1 min, 5 min, 30 min)
 *   5. it locks itself after a few idle minutes, when you leave it, or when the app goes to the background
 *   6. no screenshots or screen recording while it's open
 *   7. a record of every unlock, lock and risky action (kept on this phone only)
 */
object DevGate {
    val phoneOk = MutableStateFlow(false)          // passed the phone's screen lock for this visit
    val lockedUntil = MutableStateFlow(0L)
    val audit = MutableStateFlow<List<String>>(emptyList())
    val autoLockMin = MutableStateFlow(3)
    /** Set just before we open a file picker / share sheet ourselves, so that isn't "leaving". */
    @Volatile var allowLeave = false

    private lateinit var prefs: SharedPreferences
    private var fails = 0

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("devgate", Context.MODE_PRIVATE)
        fails = prefs.getInt("fails", 0)
        lockedUntil.value = prefs.getLong("lockedUntil", 0L)
        autoLockMin.value = prefs.getInt("autoLock", 3)
        val a = try { JSONArray(prefs.getString("audit", "[]")) } catch (e: Exception) { JSONArray() }
        audit.value = (0 until a.length()).map { a.optString(it) }
    }

    fun lockRemainingMs(): Long = (lockedUntil.value - System.currentTimeMillis()).coerceAtLeast(0L)

    fun setAutoLock(min: Int) {
        autoLockMin.value = min
        if (::prefs.isInitialized) prefs.edit().putInt("autoLock", min).apply()
    }

    /** From IRIS's answer to a developer login. */
    fun onLoginResult(ok: Boolean) {
        if (!::prefs.isInitialized) return
        if (ok) {
            fails = 0
            log("Unlocked")
        } else {
            fails++
            log("Wrong developer login ($fails)")
            val wait = when {
                fails >= 7 -> 30 * 60_000L
                fails >= 5 -> 5 * 60_000L
                fails >= 3 -> 60_000L
                else -> 0L
            }
            if (wait > 0) {
                lockedUntil.value = System.currentTimeMillis() + wait
                log("Locked for ${wait / 60_000} min after $fails wrong tries")
            }
        }
        prefs.edit().putInt("fails", fails).putLong("lockedUntil", lockedUntil.value).apply()
    }

    fun lock(reason: String) {
        if (Iris.devUnlocked.value || phoneOk.value) log("Locked ($reason)")
        phoneOk.value = false
        if (Iris.devUnlocked.value) Iris.devLogout()
    }

    fun log(event: String) {
        if (!::prefs.isInitialized) return
        val t = SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()).format(Date())
        val l = (audit.value + "$t  $event").takeLast(60)
        audit.value = l
        val arr = JSONArray()
        l.forEach { arr.put(it) }
        prefs.edit().putString("audit", arr.toString()).apply()
    }
}
