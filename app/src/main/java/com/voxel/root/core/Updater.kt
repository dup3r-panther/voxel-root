package com.voxel.root.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/** Finds and installs new Voxel Root releases from GitHub. Made by dup3r. */
data class ReleaseInfo(val version: String, val apkUrl: String, val apkSize: Long)

data class UpdateStatus(
    val busy: Boolean = false,
    val progress: Int = -1,
    val message: String = "Not checked yet",
    val error: String? = null,
)

object Updater {
    const val REPO = "dup3r-panther/voxel-root"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val USER_AGENT = "VoxelRoot"

    var status by mutableStateOf(UpdateStatus())
        private set

    private val busy = AtomicBoolean(false)

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    }.getOrDefault("0")

    /** Runs a check, downloads a newer release and installs it. Safe to call from any thread. */
    fun checkAndUpdate(context: Context, auto: Boolean = false) {
        if (!busy.compareAndSet(false, true)) return
        val app = context.applicationContext
        try {
            status = UpdateStatus(busy = true, message = "Checking GitHub for updates")
            val info = fetchLatest()
            val current = currentVersion(app)
            if (compareVersions(info.version, current) <= 0) {
                status = UpdateStatus(message = "Up to date (v$current)")
                return
            }
            if (auto && !Prefs.load(app).autoUpdate) {
                status = UpdateStatus(message = "Update ${info.version} available")
                return
            }
            status = UpdateStatus(busy = true, message = "Downloading v${info.version}", progress = 0)
            val file = download(app, info) { pct ->
                status = UpdateStatus(busy = true, message = "Downloading v${info.version}", progress = pct)
            }
            status = UpdateStatus(busy = true, message = "Installing v${info.version}")
            val msg = install(app, file, info.version)
            status = UpdateStatus(message = msg)
        } catch (t: Throwable) {
            status = UpdateStatus(error = t.message ?: t.javaClass.simpleName)
        } finally {
            busy.set(false)
        }
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        return conn
    }

    private fun fetchLatest(): ReleaseInfo {
        val conn = open(API_URL)
        try {
            val code = conn.responseCode
            if (code != 200) error("GitHub API returned HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val version = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            var apkUrl: String? = null
            var apkSize = 0L
            var fallbackUrl: String? = null
            var fallbackSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name")
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    val url = a.optString("browser_download_url")
                    val size = a.optLong("size")
                    if (version.isNotEmpty() && name.contains(version)) {
                        apkUrl = url
                        apkSize = size
                        break
                    }
                    if (fallbackUrl == null) {
                        fallbackUrl = url
                        fallbackSize = size
                    }
                }
            }
            if (apkUrl == null) {
                apkUrl = fallbackUrl
                apkSize = fallbackSize
            }
            if (version.isEmpty() || apkUrl.isNullOrEmpty()) {
                error("No APK asset in the latest GitHub release")
            }
            return ReleaseInfo(version, apkUrl, apkSize)
        } finally {
            conn.disconnect()
        }
    }

    private fun download(app: Context, info: ReleaseInfo, onProgress: (Int) -> Unit): File {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "VoxelRoot-${info.version}.apk")
        if (out.isFile && out.length() > 0L && (info.apkSize <= 0L || out.length() == info.apkSize)) {
            onProgress(100)
            return out
        }
        val tmp = File(dir, "VoxelRoot-${info.version}.apk.part")
        val conn = open(info.apkUrl)
        try {
            val code = conn.responseCode
            if (code != 200) error("Download failed with HTTP $code")
            val total = if (conn.contentLengthLong > 0L) conn.contentLengthLong else info.apkSize
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0L) {
                            val pct = ((done * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (tmp.length() <= 0L) error("Downloaded APK is empty")
        if (out.exists()) out.delete()
        if (!tmp.renameTo(out)) {
            tmp.copyTo(out, overwrite = true)
            tmp.delete()
        }
        onProgress(100)
        return out
    }

    private fun install(app: Context, file: File, version: String): String {
        val rootProbe = runCatching { RootShell.exec("id -u", 8) }.getOrNull()
        val isRoot = rootProbe?.first == true && rootProbe.second.trim() == "0"
        if (isRoot) {
            val remote = "/data/local/tmp/voxel-update.apk"
            val cmd = "cp '${file.absolutePath}' $remote && pm install -r $remote"
            val r = runCatching { RootShell.exec(cmd, 240) }.getOrNull()
            if (r?.first == true && r.second.contains("Success", ignoreCase = true)) {
                file.delete()
                return "Updated to v$version"
            }
        }
        val installed = installOverAdb(app, file)
        if (installed) {
            file.delete()
            return "Updated to v$version"
        }
        return installWithIntent(app, file)
    }

    private fun installOverAdb(app: Context, file: File): Boolean = runCatching {
        val serial = AdbBinary.firstSerial(AdbBinary.devices(app).out) ?: return false
        val r = AdbBinary.run(app, 300, "-s", serial, "install", "-r", file.absolutePath)
        r.code == 0 && r.out.contains("Success", ignoreCase = true)
    }.getOrDefault(false)

    private fun installWithIntent(app: Context, file: File): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !app.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                app.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${app.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return "Update downloaded. Allow installs for Voxel Root, then check again"
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
        return "Update downloaded. Confirm the install on screen"
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val pb = b.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }
}

// Made by dup3r
