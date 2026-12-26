package com.voxel.root.core

import android.content.Context
import android.content.pm.ApplicationInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * Runs the bundled adb client (libadb.so) from the install. Every call uses a
 * private server port so it never fights a system adb server.
 */
object AdbBinary {
    private const val SERVER_PORT = 5038

    @Volatile
    private var cachedBin: File? = null

    data class Result(val code: Int, val out: String)

    private fun workDir(context: Context): File =
        File(context.filesDir, "adb-home").apply { mkdirs() }

    fun locate(context: Context): File? {
        cachedBin?.let { return it }
        val ctx = context.applicationContext
        val found = findBinary(ctx)
        cachedBin = found
        return found
    }

    fun present(context: Context): Boolean = locate(context)?.isFile == true

    private fun findBinary(context: Context): File? {
        val info: ApplicationInfo = context.applicationInfo
        val candidates = ArrayList<File>()
        info.nativeLibraryDir?.let { candidates.add(File(it, "libadb.so")) }
        info.sourceDir?.let { File(it).parentFile }?.let { dir ->
            candidates.add(File(dir, "lib/arm64/libadb.so"))
            candidates.add(File(dir, "lib/arm64-v8a/libadb.so"))
            candidates.add(File(dir, "lib/libadb.so"))
        }
        var fallback: File? = null
        for (file in candidates) {
            if (!file.isFile) continue
            if (file.canExecute()) return file
            if (fallback == null) fallback = file
        }
        return fallback?.let { extract(context) ?: it } ?: extract(context)
    }

    private fun extract(context: Context): File? = runCatching {
        val apk = File(context.applicationInfo.sourceDir)
        if (!apk.isFile) return null
        val out = File(context.cacheDir, "libadb.so")
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry("lib/arm64-v8a/libadb.so") ?: return null
            zip.getInputStream(entry).use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
        }
        out.setExecutable(true, false)
        if (out.isFile) out else null
    }.getOrNull()

    fun run(context: Context, timeoutSec: Int, vararg args: String): Result {
        val ctx = context.applicationContext
        val bin = locate(ctx) ?: return Result(-1, "adb binary missing from the install")
        val command = ArrayList<String>().apply {
            add(bin.absolutePath)
            add("-P")
            add(SERVER_PORT.toString())
            addAll(args)
        }
        var process: Process? = null
        return try {
            val builder = ProcessBuilder(command)
            builder.directory(ctx.filesDir)
            builder.redirectErrorStream(true)
            builder.environment().apply {
                put("HOME", workDir(ctx).absolutePath)
                put("TMPDIR", ctx.cacheDir.absolutePath)
                put("ADB_MDNS", "1")
                put("PATH", "/system/bin:/system/xbin:/vendor/bin")
            }
            val p = builder.start()
            process = p
            runCatching { p.outputStream.close() }

            val buffer = ByteArrayOutputStream()
            val reader = Thread {
                val chunk = ByteArray(8192)
                try {
                    p.inputStream.use { input ->
                        while (true) {
                            val n = input.read(chunk)
                            if (n <= 0) break
                            synchronized(buffer) {
                                val room = 1024 * 1024 - buffer.size()
                                if (room > 0) buffer.write(chunk, 0, minOf(n, room))
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            reader.isDaemon = true
            reader.start()

            val finished = p.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
            if (!finished) p.destroyForcibly()
            reader.join(1500)
            val out = synchronized(buffer) { buffer.toString("UTF-8") }
            Result(if (finished) p.exitValue() else -9, out)
        } catch (t: Throwable) {
            Result(-1, t.toString())
        } finally {
            process?.let { if (it.isAlive) it.destroyForcibly() }
        }
    }

    fun startServer(context: Context): Result = run(context, 60, "start-server")
    fun killServer(context: Context): Result = run(context, 15, "kill-server")
    fun devices(context: Context): Result = run(context, 25, "devices")
    fun connect(context: Context, target: String): Result = run(context, 30, "connect", target)
    fun pair(context: Context, target: String, code: String): Result =
        run(context, 70, "pair", target, code)

    fun mdns(context: Context): Result = run(context, 6, "mdns", "services")

    fun shell(context: Context, serial: String, command: String, timeoutSec: Int = 60): Result =
        run(context, timeoutSec, "-s", serial, "shell", command)

    fun push(context: Context, serial: String, local: String, remote: String): Result =
        run(context, 120, "-s", serial, "push", local, remote)

    fun firstSerial(devicesOut: String?): String? {
        if (devicesOut == null) return null
        for (raw in devicesOut.split("\n")) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("List of devices") ||
                line.startsWith("*") || line.startsWith("adb server")
            ) continue
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 2 && parts[1] == "device") return parts[0]
        }
        return null
    }
}

// Made by dup3r
