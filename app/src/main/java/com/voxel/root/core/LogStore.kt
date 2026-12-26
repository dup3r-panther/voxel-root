package com.voxel.root.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.voxel.root.VoxelApp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves app logs to a file so they survive restarts and can be pulled over adb.
 * The log lives in the app's private files dir and is trimmed when it gets big.
 */
object LogStore {

    private const val MAX_BYTES = 512 * 1024
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun file(context: Context): File =
        File(context.filesDir, "logs/voxel.log").apply { parentFile?.mkdirs() }

    fun exportDir(context: Context): File =
        context.getExternalFilesDir(null) ?: context.filesDir

    @Synchronized
    fun append(tag: String, text: String) {
        val ctx = runCatching { VoxelApp.appContext }.getOrNull() ?: return
        runCatching {
            val f = file(ctx)
            val line = "${stamp.format(Date())} [$tag] $text\n"
            if (f.length() + line.length > MAX_BYTES) trim(f)
            f.appendText(line)
        }
    }

    private fun trim(f: File) {
        val bytes = f.readBytes()
        if (bytes.size <= MAX_BYTES / 2) return
        val keep = bytes.copyOfRange(bytes.size / 3, bytes.size)
        // Start at the first full line so a cut line does not stay in the log.
        val cut = keep.indexOf('\n'.code.toByte())
        f.writeBytes(if (cut in 0 until keep.size - 1) keep.copyOfRange(cut + 1, keep.size) else keep)
    }

    /** Reads saved log lines back into engine entries (oldest first). */
    @Synchronized
    fun readTail(context: Context, maxLines: Int = 300): List<LogEntry> {
        val f = file(context)
        if (!f.isFile) return emptyList()
        val lines = runCatching { f.readLines() }.getOrDefault(emptyList())
        return lines.takeLast(maxLines).mapNotNull { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@mapNotNull null
            val open = line.indexOf('[')
            val close = line.indexOf(']')
            if (open > 0 && close > open) {
                val time = line.substring(0, open).trim().substringAfter(' ')
                LogEntry(time, line.substring(open + 1, close), line.substring(close + 1).trim())
            } else {
                LogEntry("", "EXEC", line)
            }
        }
    }

    private fun combined(context: Context, extra: String? = null): String = buildString {
        val f = file(context)
        if (f.isFile) append(runCatching { f.readText() }.getOrDefault(""))
        if (!extra.isNullOrBlank()) {
            if (isNotEmpty() && !endsWith("\n")) append("\n")
            append(extra)
        }
    }

    /** Copies the log to the app's external files dir so it can be pulled over adb. */
    @Synchronized
    fun export(context: Context, extra: String? = null): File {
        val out = File(exportDir(context), "voxel-log.txt")
        out.writeText(combined(context, extra))
        return out
    }

    /** Writes the full log, with device info, to a file the FileProvider can share. */
    @Synchronized
    fun shareFile(context: Context): File {
        val out = File(context.cacheDir, "updates/voxel-log.txt")
        out.parentFile?.mkdirs()
        val header = buildString {
            append("Voxel Root log v${SystemUx.VERSION}\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})\n")
            append("Android: ${Build.VERSION.RELEASE} (build ${Build.VERSION.INCREMENTAL})\n")
            append("Kernel: ${System.getProperty("os.version") ?: "unknown"}\n")
            append("Package: ${context.packageName}\n----\n")
        }
        out.writeText(header + combined(context))
        return out
    }

    /** Copies the log and opens a new GitHub issue on the project repo with the log filled in. */
    fun sendToGitHub(context: Context): Boolean {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Voxel Root log", combined(context)))
        }
        return runCatching {
            val full = combined(context)
            val head = full.take(900)
            val tail = full.takeLast(2600)
            val body = buildString {
                append("Log from the headset (start and end):\n\n```\n")
                append(head)
                if (full.length > head.length + tail.length) append("\n... [middle cut] ...\n")
                append(tail)
                append("\n```\n\n")
                append("Full log copied to clipboard. For the full file, use Settings > LOGS > Save log file.\n")
            }
            val title = "Voxel Root ${SystemUx.VERSION} log - ${Build.MODEL} ${Build.VERSION.INCREMENTAL}"
            val url = "https://github.com/dup3r-panther/voxel-root/issues/new" +
                "?title=" + Uri.encode(title) + "&body=" + Uri.encode(body)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Opens the Android share sheet with the log file, or copies it if sharing is not available. */
    fun share(context: Context): Boolean {
        return runCatching {
            val f = shareFile(context)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", f)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Voxel Root log v${SystemUx.VERSION}")
                putExtra(Intent.EXTRA_TEXT, "Voxel Root log v${SystemUx.VERSION} - ${Build.MODEL}, build ${Build.VERSION.INCREMENTAL}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, "Share Voxel Root log").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        }.getOrElse {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Voxel Root log", combined(context)))
            }
            false
        }
    }
}

// Made by dup3r
