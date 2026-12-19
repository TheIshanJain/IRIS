package com.cuteeyes.app

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Android hands every phone notification to this service once the user allows
 * "Notification access" for IRIS. Reference:
 * developer.android.com/reference/android/service/notification/NotificationListenerService
 */
class IrisNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        Iris.init(this)
        Iris.listenerConnected.value = true
        MusicWatcher.start(this)            // music playing -> IRIS wears headphones (2.3)
    }

    override fun onListenerDisconnected() {
        Iris.listenerConnected.value = false
        MusicWatcher.stop()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Iris.init(this)
        try {
            checkCall(sbn)
            Iris.onPhoneNotification(sbn)
        } catch (e: Exception) {
            // never crash the listener because of one odd notification
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        try {
            Iris.onCallEnded(sbn.key)
        } catch (_: Exception) {
        }
    }

    /** Phone (and WhatsApp, Meet...) calls: Android marks them with the "call" category. */
    private fun checkCall(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (n.category != Notification.CATEGORY_CALL) return
        val type = if (Build.VERSION.SDK_INT >= 31) n.extras.getInt(Notification.EXTRA_CALL_TYPE, 0) else 0
        // EXTRA_CALL_TYPE: 1 = incoming, 2 = ongoing, 3 = screening (Android hides the named constants)
        val incoming = if (type != 0) type == 1 else n.fullScreenIntent != null
        if (incoming) {
            val from = (n.extras.getCharSequence(Notification.EXTRA_TITLE) ?: "").toString()
            val app = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
            } catch (_: Exception) {
                ""
            }
            Iris.onIncomingCall(sbn.key, from, app)
        } else {
            Iris.onCallEnded(sbn.key)       // answered (now an ongoing call) or missed
        }
    }

    companion object {
        /** Has the user granted notification access? */
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, IrisNotificationListener::class.java).flattenToString()
            return flat.split(':').any { it == me }
        }
    }
}
