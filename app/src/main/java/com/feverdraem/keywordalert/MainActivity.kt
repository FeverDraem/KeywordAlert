package com.feverdraem.keywordalert

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import java.text.DateFormat
import java.util.Date

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private lateinit var accessStatus: TextView
    private lateinit var accessButton: Button
    private lateinit var keywordsBox: EditText
    private lateinit var appsSummary: TextView
    private lateinit var soundSummary: TextView
    private lateinit var matchesView: TextView
    private lateinit var updateStatus: TextView

    private val pickTone = 42

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Alerter.ensureChannel(this)
        buildUi()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        super.onPause()
        saveKeywords()
    }

    // ---------- UI ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun header(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(22), 0, dp(6))
    }

    private fun body(text: String = "") = TextView(this).apply {
        this.text = text
        textSize = 14f
        setPadding(0, dp(2), 0, dp(6))
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun toggle(text: String, initial: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        this.text = text
        textSize = 15f
        isChecked = initial
        setPadding(0, dp(8), 0, dp(8))
        setOnCheckedChangeListener { _, c -> onChange(c) }
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(40))
        }
        val scroll = ScrollView(this).apply { addView(root) }
        // Keep content clear of the status bar / nav bar / keyboard (Android 15+ draws edge to edge)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "Keyword Alert"
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, 0)
        })
        root.addView(body("Version ${BuildConfig.VERSION_NAME}"))

        // Step 1: notification access
        root.addView(header("1. Notification access"))
        accessStatus = body()
        root.addView(accessStatus)
        accessButton = button("Grant notification access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        root.addView(accessButton)
        root.addView(body("If the switch is greyed out (\"Restricted setting\"), tap below, then the ⋮ menu in the top corner → \"Allow restricted settings\", then try again."))
        root.addView(button("Open App info") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })

        // Step 2: keywords
        root.addView(header("2. Keywords"))
        root.addView(body("One word or phrase per line. Not case-sensitive, whole words only."))
        keywordsBox = EditText(this).apply {
            setText(prefs.keywordsText)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            gravity = Gravity.TOP
        }
        root.addView(keywordsBox)
        root.addView(button("Save keywords") {
            saveKeywords()
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        })

        // Step 3: which apps
        root.addView(header("3. Which apps to watch"))
        appsSummary = body()
        root.addView(appsSummary)
        root.addView(button("Choose apps…") { pickApps() })

        // Step 4: sound
        root.addView(header("4. Alert"))
        root.addView(toggle("Alerts on", prefs.enabled) { prefs.enabled = it })
        root.addView(toggle("Ring even when phone is on silent (uses alarm volume)", prefs.useAlarmVolume) {
            prefs.useAlarmVolume = it
        })
        root.addView(toggle("Vibrate", prefs.vibrate) { prefs.vibrate = it })
        soundSummary = body()
        root.addView(soundSummary)
        root.addView(button("Choose a different tone…") { chooseTone() })
        root.addView(button("Use the built-in chime") {
            prefs.soundUri = null
            refresh()
        })
        root.addView(button("Test alert") {
            Alerter.alert(this, "VTO", "This is a test. VTO available for tomorrow!", "Keyword Alert", null)
        })

        // Recent matches
        root.addView(header("Recent matches"))
        matchesView = body().apply { setTextIsSelectable(true) }
        root.addView(matchesView)
        root.addView(button("Clear list") {
            prefs.matchLog = emptyList()
            refresh()
        })

        // Updates
        root.addView(header("Updates"))
        root.addView(body("Pulls the newest release from github.com/${BuildConfig.UPDATE_REPO}"))
        updateStatus = body()
        root.addView(updateStatus)
        root.addView(button("Check for update") { checkForUpdate() })
        root.addView(body("GitHub token (only needed if the repo is private):"))
        val tokenBox = EditText(this).apply {
            setText(prefs.githubToken)
            hint = "leave empty for a public repo"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        root.addView(tokenBox)
        root.addView(button("Save token") {
            prefs.githubToken = tokenBox.text.toString()
            Toast.makeText(this, "Token saved", Toast.LENGTH_SHORT).show()
        })
    }

    private fun refresh() {
        val granted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        accessStatus.text = if (granted) "✅ Access granted — the app is listening." else "❌ Not granted yet. The app can't see notifications until you allow it."
        accessButton.visibility = if (granted) View.GONE else View.VISIBLE

        val watched = prefs.watchedPackages
        appsSummary.text = if (watched.isEmpty()) "Watching all apps." else
            "Watching: " + watched.joinToString(", ") { labelFor(it) }

        soundSummary.text = "Tone: " + (prefs.soundUri?.let {
            RingtoneManager.getRingtone(this, Uri.parse(it))?.getTitle(this) ?: "Custom"
        } ?: "Built-in chime")

        val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val log = prefs.matchLog
        matchesView.text = if (log.isEmpty()) "Nothing yet." else log.joinToString("\n\n") { line ->
            val p = line.split('\u001F')
            if (p.size < 3) line else "${df.format(Date(p[0].toLongOrNull() ?: 0))} · ${p[1]}\n${p[2]}"
        }
    }

    private fun saveKeywords() {
        if (::keywordsBox.isInitialized) prefs.keywordsText = keywordsBox.text.toString()
    }

    private fun labelFor(pkg: String) = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    // ---------- App picker ----------

    private fun pickApps() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != packageName }
            .map { it to labelFor(it) }
            .sortedBy { it.second.lowercase() }
        val current = prefs.watchedPackages
        val checked = BooleanArray(apps.size) { apps[it].first in current }

        AlertDialog.Builder(this)
            .setTitle("Only watch these apps")
            .setMultiChoiceItems(apps.map { it.second }.toTypedArray(), checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("Save") { _, _ ->
                prefs.watchedPackages = apps.filterIndexed { i, _ -> checked[i] }.map { it.first }.toSet()
                refresh()
            }
            .setNeutralButton("Watch all apps") { _, _ ->
                prefs.watchedPackages = emptySet()
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Tone picker ----------

    @Suppress("DEPRECATION")
    private fun chooseTone() {
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alert tone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
            prefs.soundUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
        }
        startActivityForResult(i, pickTone)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickTone && resultCode == RESULT_OK) {
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            prefs.soundUri = uri?.toString()
            refresh()
        }
    }

    // ---------- Updates ----------

    private fun checkForUpdate() {
        if (!packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(this)
                .setTitle("One-time permission")
                .setMessage("To install updates, allow Keyword Alert to install apps. Turn on the switch on the next screen, then come back and tap Check for update again.")
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        updateStatus.text = "Checking…"
        Thread {
            try {
                val rel = Updater.findNewer(BuildConfig.UPDATE_REPO, BuildConfig.VERSION_NAME, prefs.githubToken)
                if (rel == null) {
                    runOnUiThread { updateStatus.text = "You're on the latest version (${BuildConfig.VERSION_NAME})." }
                    return@Thread
                }
                runOnUiThread { updateStatus.text = "Downloading ${rel.version}…" }
                val apk = Updater.download(this, rel, prefs.githubToken) { pct ->
                    runOnUiThread { updateStatus.text = "Downloading ${rel.version}… $pct%" }
                }
                runOnUiThread {
                    updateStatus.text = "Version ${rel.version} downloaded. Tap Update on the next screen."
                    Updater.install(this, apk)
                }
            } catch (t: Throwable) {
                runOnUiThread { updateStatus.text = "Update check failed: ${t.message ?: t.javaClass.simpleName}" }
            }
        }.start()
    }
}
