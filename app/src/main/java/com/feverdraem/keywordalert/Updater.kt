package com.feverdraem.keywordalert

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the GitHub repo's latest release. If it's newer than this app, downloads the
 * .apk attached to it and opens Android's installer.
 */
object Updater {

    data class Release(val version: String, val apkUrl: String, val apiUrl: String, val notes: String)

    /** Runs on a background thread. Returns null if there is no newer version. */
    fun findNewer(repo: String, currentVersion: String, token: String): Release? {
        val conn = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "KeywordAlert")
        if (token.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        val code = conn.responseCode
        if (code == 401) throw IllegalStateException("GitHub rejected the token. Check it hasn't expired.")
        if (code == 404) throw IllegalStateException(
            if (token.isEmpty()) "No releases found. If the repo is private, add a GitHub token below."
            else "No releases found in $repo yet (or the token can't see this repo)."
        )
        if (code != 200) throw IllegalStateException("GitHub replied with error $code.")
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })

        val tag = json.getString("tag_name").removePrefix("v").removePrefix("V")
        if (compareVersions(tag, currentVersion) <= 0) return null

        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk", ignoreCase = true)) {
                return Release(tag, a.getString("browser_download_url"), a.getString("url"), json.optString("body", ""))
            }
        }
        throw IllegalStateException("Release $tag has no .apk file attached.")
    }

    /** Runs on a background thread. */
    fun download(context: Context, release: Release, token: String, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "KeywordAlert-${release.version}.apk")

        // Private repos must download through the API with the token; public ones use the plain link.
        var url = URL(if (token.isNotEmpty()) release.apiUrl else release.apkUrl)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) { // GitHub redirects downloads to its file servers
            conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "KeywordAlert")
            if (url.host == "api.github.com") {
                conn.setRequestProperty("Accept", "application/octet-stream")
                // Only send the token to GitHub itself, never to the file server it redirects to.
                if (token.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $token")
            }
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            val code = conn.responseCode
            if (code in 300..399 && redirects++ < 5) {
                url = URL(url, conn.getHeaderField("Location"))
                conn.disconnect()
                continue
            }
            if (code != 200) throw IllegalStateException("Download failed (error $code).")
            break
        }
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val r = input.read(buf)
                    if (r < 0) break
                    output.write(buf, 0, r)
                    done += r
                    if (total > 0) onProgress((done * 100 / total).toInt())
                }
            }
        }
        return out
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** "0.0.10" > "0.0.9" etc. */
    fun compareVersions(a: String, b: String): Int {
        val pa = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
