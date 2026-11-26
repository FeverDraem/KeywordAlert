package com.feverdraem.keywordalert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.VibrationEffect
import android.os.VibratorManager

/** Plays the special tone, vibrates, and shows a "Keyword spotted" notification. */
object Alerter {
    private const val CHANNEL_ID = "keyword_matches"
    private var player: MediaPlayer? = null

    fun builtInSound(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.vto_chime}")

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, "Keyword matches", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shown when a watched keyword appears. The app plays its own tone."
                setSound(null, null) // we play the tone ourselves so it can use alarm volume
                enableVibration(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun alert(
        context: Context,
        keyword: String,
        text: String,
        appLabel: String,
        tapIntent: PendingIntent?,
    ) {
        val prefs = Prefs(context)
        playSound(context, prefs)
        if (prefs.vibrate) vibrate(context)
        showNotification(context, keyword, text, appLabel, tapIntent)
    }

    fun playSound(context: Context, prefs: Prefs = Prefs(context)) {
        val uri = prefs.soundUri?.let { Uri.parse(it) } ?: builtInSound(context)
        val usage = if (prefs.useAlarmVolume) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
        try {
            player?.release()
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context.applicationContext, uri)
                setOnCompletionListener { it.release(); if (player === it) player = null }
                prepare()
                start()
            }
        } catch (t: Throwable) {
            // Custom tone missing or unreadable: fall back to the built-in chime once.
            if (prefs.soundUri != null) {
                prefs.soundUri = null
                playSound(context, prefs)
            }
        }
    }

    private fun vibrate(context: Context) {
        val vm = context.getSystemService(VibratorManager::class.java) ?: return
        val pattern = longArrayOf(0, 250, 120, 250, 120, 600)
        vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    private fun showNotification(
        context: Context,
        keyword: String,
        text: String,
        appLabel: String,
        tapIntent: PendingIntent?,
    ) {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        val fallback = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setContentTitle("\"$keyword\" in $appLabel")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(tapIntent ?: fallback) // tapping opens the original chat if possible
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        try {
            nm.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
        } catch (_: SecurityException) {
            // Notification permission not granted; the sound still played.
        }
    }
}
