package com.example.smsguard

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifListener : NotificationListenerService() {
    private var lastKey = ""
    private var lastTime = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val p = Forwarder.prefs(this)
        if (!p.getBoolean("notif_on", false)) return
        val pkg = sbn.packageName
        if (pkg == packageName) return
        val allowed = (p.getString("notif_apps", "") ?: "")
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (allowed.isNotEmpty() && pkg !in allowed) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        if (title.isEmpty() && text.isEmpty()) return
        val key = "$pkg|$title|$text"
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastTime < 5000) return
        lastKey = key
        lastTime = now
        Forwarder.forward(applicationContext, "🔔 $pkg\n$title\n$text")
    }
}
