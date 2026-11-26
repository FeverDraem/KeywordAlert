package com.feverdraem.keywordalert

import android.content.Context
import android.content.SharedPreferences

/** All saved settings live here. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** One keyword or phrase per line. */
    var keywordsText: String
        get() = sp.getString("keywords", "VTO\nvoluntary time off") ?: ""
        set(v) = sp.edit().putString("keywords", v).apply()

    val keywords: List<String>
        get() = keywordsText.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** Package names to watch. Empty = watch every app. */
    var watchedPackages: Set<String>
        get() = sp.getStringSet("watched", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("watched", v).apply()

    /** Play through the alarm volume so it still rings when the phone is on silent/vibrate. */
    var useAlarmVolume: Boolean
        get() = sp.getBoolean("alarmVolume", true)
        set(v) = sp.edit().putBoolean("alarmVolume", v).apply()

    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()

    /** Custom tone picked by the user, or null for the built-in chime. */
    var soundUri: String?
        get() = sp.getString("soundUri", null)
        set(v) = sp.edit().putString("soundUri", v).apply()

    /** Optional GitHub token, only needed if the repo is private. */
    var githubToken: String
        get() = sp.getString("githubToken", "") ?: ""
        set(v) = sp.edit().putString("githubToken", v.trim()).apply()

    /** Recent matches, newest first. Each entry: "time\u001Fapp\u001Ftext". */
    var matchLog: List<String>
        get() = sp.getString("matchLog", "")!!.split('\u001E').filter { it.isNotEmpty() }
        set(v) = sp.edit().putString("matchLog", v.take(30).joinToString("\u001E")).apply()

    fun addMatch(time: Long, app: String, text: String) {
        val clean = text.replace('\u001E', ' ').replace('\u001F', ' ')
        matchLog = listOf("$time\u001F$app\u001F$clean") + matchLog
    }

    /** Keys of messages already alerted on, so re-posted chat notifications don't ring twice. */
    fun seenRecently(key: String, now: Long): Boolean {
        val entries = sp.getString("seen", "")!!.split('\u001E').filter { it.isNotEmpty() }
            .mapNotNull { e -> e.split('\u001F').takeIf { it.size == 2 }?.let { it[0] to it[1].toLongOrNull() } }
            .filter { (_, t) -> t != null && now - t < 12 * 60 * 60 * 1000L } // remember for 12 hours
        val hit = entries.any { it.first == key }
        val updated = (if (hit) entries else listOf(key to now) + entries).take(300)
        sp.edit().putString("seen", updated.joinToString("\u001E") { "${it.first}\u001F${it.second}" }).apply()
        return hit
    }
}
