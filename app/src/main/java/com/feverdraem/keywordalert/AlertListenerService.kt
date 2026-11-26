package com.feverdraem.keywordalert

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Android hands every notification on the phone to this service (once you grant
 * "Notification access"). It checks the text for your keywords and fires the alert.
 */
class AlertListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        // Mark whatever is already on screen as "seen" so turning the app on
        // doesn't ring for old messages.
        try {
            activeNotifications?.forEach { check(it, silent = true) }
        } catch (_: Throwable) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            check(sbn, silent = false)
        } catch (_: Throwable) { }
    }

    private fun check(sbn: StatusBarNotification, silent: Boolean) {
        if (sbn.packageName == packageName) return
        val prefs = Prefs(this)
        if (!prefs.enabled) return
        val watched = prefs.watchedPackages
        if (watched.isNotEmpty() && sbn.packageName !in watched) return

        val n = sbn.notification
        // Group summaries just repeat their children; skip them to avoid double alerts.
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val keywords = prefs.keywords
        if (keywords.isEmpty()) return

        val now = System.currentTimeMillis()
        for (text in KeywordMatcher.extractCandidates(n)) {
            val kw = KeywordMatcher.findKeyword(text, keywords) ?: continue
            val key = sbn.packageName + "|" + text.trim().lowercase().hashCode()
            if (prefs.seenRecently(key, now)) continue
            if (silent) continue

            val label = appLabel(sbn.packageName)
            prefs.addMatch(now, label, text)
            Alerter.alert(this, kw, text, label, n.contentIntent)
            return // one alert per notification is plenty
        }
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        pkg
    }
}
