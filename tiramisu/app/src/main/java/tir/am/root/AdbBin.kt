package tir.am.root

import android.content.Context
import android.content.pm.ApplicationInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile









object AdbBin {

    const val SERVER_PORT = 5038

    private var cachedBin: File? = null

    private fun home(ctx: Context): File =
        File(ctx.filesDir, "adbhome").apply { mkdirs() }

    fun bin(context: Context): File? {
        cachedBin?.let { return it }
        val c = context.applicationContext
        val b = findLibBin(c)
        cachedBin = b
        return b
    }

    fun present(context: Context): Boolean = bin(context)?.isFile == true

    private fun findLibBin(ctx: Context): File? {
        val ai: ApplicationInfo = ctx.applicationInfo
        val candidates = ArrayList<File>()
        if (ai.nativeLibraryDir != null) {
            candidates.add(File(ai.nativeLibraryDir, "libadb.so"))
        }
        val pkgDir = ai.sourceDir?.let { File(it).parentFile }
        if (pkgDir != null) {
            candidates.add(File(pkgDir, "lib/arm64/libadb.so"))
            candidates.add(File(pkgDir, "lib/arm64-v8a/libadb.so"))
            candidates.add(File(pkgDir, "lib/libadb.so"))
        }
        var firstFile: File? = null
        for (f in candidates) {
            if (f.isFile) {
                if (f.canExecute()) return f
                if (firstFile == null) firstFile = f
            }
        }
        return firstFile?.let {
            extractLib(ctx) ?: it
        } ?: extractLib(ctx)
    }

    private fun extractLib(ctx: Context): File? = try {
        val apk = File(ctx.applicationInfo.sourceDir)
        if (!apk.isFile) {
            null
        } else {
            val out = File(ctx.cacheDir, "libadb.so")
            ZipFile(apk).use { z ->
                val e = z.getEntry("lib/arm64-v8a/libadb.so") ?: return null
                z.getInputStream(e).use { input ->
                    FileOutputStream(out).use { fo ->
                        val b = ByteArray(65536)
                        while (true) {
                            val n = input.read(b)
                            if (n <= 0) break
                            fo.write(b, 0, n)
                        }
                    }
                }
            }
            out.setExecutable(true, false)
            if (out.isFile) out else null
        }
    } catch (_: Throwable) {
        null
    }

    data class Res(val code: Int, val out: String) {
        fun ok(): Boolean = code == 0
        fun oneLine(): String = out.replace('\r', ' ').replace('\n', ' ').trim()
    }

    fun run(ctx: Context, timeoutSec: Int, vararg args: String): Res {
        val c = ctx.applicationContext
        val bin = bin(c) ?: return Res(-1, "libadb.so not found")
        val cmd = ArrayList<String>().apply {
            add(bin.absolutePath)
            add("-P")
            add(SERVER_PORT.toString())
            addAll(args)
        }
        var p: Process? = null
        return try {
            val pb = ProcessBuilder(cmd)
            pb.directory(c.filesDir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env["HOME"] = home(c).absolutePath
            env["TMPDIR"] = c.cacheDir.absolutePath
            env["ADB_MDNS"] = "1"
            env["PATH"] = "/system/bin:/system/xbin:/vendor/bin"

            p = pb.start()
            try {
                p.outputStream.close()
            } catch (_: Throwable) {
            }

            val buf = ByteArrayOutputStream()
            val reader = Thread {
                val b = ByteArray(8192)
                try {
                    p!!.inputStream.use { input ->
                        while (true) {
                            val n = input.read(b)
                            if (n <= 0) break
                            synchronized(buf) {
                                val room = 1024 * 1024 - buf.size()
                                if (room > 0) buf.write(b, 0, minOf(n, room))
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            reader.isDaemon = true
            reader.start()

            val done = p.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
            if (!done) p.destroyForcibly()
            reader.join(1500)
            val out = synchronized(buf) { buf.toString("UTF-8") }
            Res(if (done) p.exitValue() else -9, out)
        } catch (t: Throwable) {
            Res(-1, t.toString())
        } finally {
            p?.let { if (it.isAlive) it.destroyForcibly() }
        }
    }

    fun startServer(ctx: Context) = run(ctx, 60, "start-server")
    fun killServer(ctx: Context) = run(ctx, 15, "kill-server")
    fun devices(ctx: Context) = run(ctx, 25, "devices")
    fun connect(ctx: Context, hostPort: String) = run(ctx, 30, "connect", hostPort)
    fun pair(ctx: Context, hostPort: String, code: String) =
        run(ctx, 70, "pair", hostPort, code)

    fun mdnsServices(ctx: Context) = run(ctx, 6, "mdns", "services")

    fun shell(ctx: Context, command: String) =
        run(ctx, 30, "shell", command)

    fun push(ctx: Context, local: String, remote: String) =
        run(ctx, 120, "push", local, remote)

    fun push(ctx: Context, serial: String, local: String, remote: String) =
        run(ctx, 120, "-s", serial, "push", local, remote)

    fun shell(ctx: Context, serial: String, cmd: String, timeoutSec: Int = 60) =
        run(ctx, timeoutSec, "-s", serial, "shell", cmd)

    fun firstSerial(devicesOut: String?): String? {
        if (devicesOut == null) return null
        for (raw in devicesOut.split("\n")) {
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("List of devices") ||
                line.startsWith("*") || line.startsWith("adb server")
            ) continue
            val parts = line.split("\\s+".toRegex())
            if (parts.size >= 2 && parts[1] == "device") return parts[0]
        }
        return null
    }
}
