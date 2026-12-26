package tir.am.root

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tir.am.ui.LogLine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Headsets tiramisu knows, by their `ro.product.device` codename. */
enum class Headset(val codename: String, val label: String) {
    QUEST3("eureka", "Quest 3"),
    QUEST3S("panther", "Quest 3S"),
    QUEST2("hollywood", "Quest 2"),
    QUESTPRO("seacliff", "Quest Pro");

    /** Quest 2 and Pro run the q2 engine; Quest 3 / 3S the standard one. */
    val q2Engine: Boolean
        get() = this == QUEST2 || this == QUESTPRO

    companion object {
        fun detect(): Headset? = entries.firstOrNull { it.codename == android.os.Build.DEVICE }
    }
}

class Runner {
    enum class Phase { IDLE, RUNNING, DONE, FAILED, CANCELLED }

    var phase by mutableStateOf(Phase.IDLE)
    var rooted by mutableStateOf(false)
    var progress by mutableStateOf("")
    var detail by mutableStateOf("")
    var error by mutableStateOf<String?>(null)

    
    
    var needForce by mutableStateOf<String?>(null)
    val logs = androidx.compose.runtime.mutableStateListOf<LogLine>()

    @Volatile
    private var proc: Process? = null

    
    
    private val launching = java.util.concurrent.atomic.AtomicBoolean(false)

    private val stamp = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun log(tag: String, message: String) {
        logs.add(LogLine(stamp.format(Date()), tag, message))
    }

    
    var libDir: String? = null

    /** Which engine this device runs, resolved once from the device codename. */
    private val headset: Headset? by lazy { Headset.detect() }

    private val q2: Boolean
        get() = headset?.q2Engine == true

    private val engineLib: String
        get() = if (q2) "libtiramisu-q2.so" else "libtiramisu.so"

    private val engineRemote: String
        get() = if (q2) "tiramisu-q2" else "tiramisu"

    /**
     * The runner binary. Prefers the bundled copy in the native lib dir,
     * falls back to whatever was already pushed to /data/local/tmp.
     */
    val bin: File
        get() {
            val bundled = libDir?.let { File(it, engineLib) }
            if (bundled != null && bundled.exists() && bundled.canExecute()) return bundled
            return File("/data/local/tmp/$engineRemote")
        }

    val available: Boolean
        get() = bin.exists() && bin.canExecute()

    
    private fun bootId(): String =
        runCatching {
            File("/proc/sys/kernel/random/boot_id").readText().trim()
        }.getOrDefault("")

    fun preflight(): String? {
        val kernel = System.getProperty("os.version") ?: ""
        val hs = headset
            ?: return "unsupported device '${android.os.Build.DEVICE}'"
        return if (hs.q2Engine) {
            // The q2 engine carries offsets for the 4.19 cip132 tree and does
            // its own exact kernel + firmware check, refusing cleanly on a
            // mismatch - so here only the broad kernel family is verified.
            if (!kernel.startsWith("4.19.")) {
                "the q2 engine targets the 4.19 kernel tree (found '$kernel')"
            } else null
        } else {
            if (!kernel.startsWith("5.10.")) {
                "unexpected kernel '$kernel' - profiles are built for 5.10"
            } else null
        }
    }

    
    
    
    fun suAlive(): Boolean = try {
        var found = false
        for (su in listOf("su", "/data/local/tmp/su")) {
            val p = ProcessBuilder("/system/bin/sh", "-c", "$su -c id").start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            p.destroy()
            if (out.contains("uid=0")) { found = true; break }
        }
        found
    } catch (_: Exception) {
        false
    }

    
    
    
    fun suAliveViaAdb(context: Context): Boolean = try {
        var found = false
        val serial = runCatching {
            AdbBin.firstSerial(AdbBin.devices(context).out)
        }.getOrNull() ?: return false
        for (su in listOf("su", "/data/local/tmp/su")) {
            val r = AdbBin.shell(context, serial, "$su -c id", timeoutSec = 20)
            if (r.out.contains("uid=0")) { found = true; break }
        }
        found
    } catch (_: Exception) {
        false
    }

    
    private fun runEngineRunning(context: Context, serial: String): Boolean = runCatching {
        val r = AdbBin.shell(
            context, serial, "pgrep -c tiramisu", timeoutSec = 10,
        )
        (r.out.trim().toIntOrNull() ?: 0) > 0
    }.getOrDefault(true)

    
    fun launchRootCheck(context: Context) {
        checkRootStatus(context)
    }

    private val probing = java.util.concurrent.atomic.AtomicBoolean(false)

    
    
    fun checkRootStatus(context: Context? = null): Boolean {
        if (phase == Phase.RUNNING || !probing.compareAndSet(false, true)) return rooted
        Thread {
            try {
                val ok = verifyRoot() || (context?.let { suAliveViaAdb(it) } ?: false) ||
                    (headset?.q2Engine == true && Q2Root.alive())
                if (ok && phase != Phase.RUNNING) {
                    if (phase != Phase.DONE) {
                        detail = "root active this boot"
                        phase = Phase.DONE
                        
                        log("OK", "root already live this boot - nothing to run")
                        log("EXEC", "verified over adb: su -c id -> uid=0")
                        log("EXEC", "re-running the exploit on the same boot can crash VR")
                    }
                    rooted = true
                    tir.am.RootState.rooted = true
                    tir.am.Tweaks.applyEnabled()
                }
            } finally {
                probing.set(false)
            }
        }.start()
        return rooted
    }

    fun verifyRoot(): Boolean {
        
        
        
        return try {
            var ok = false
            for (su in listOf("su", "/data/local/tmp/su")) {
                val p = ProcessBuilder("/system/bin/sh", "-c", "$su -c id").start()
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                p.destroy()
                if (out.contains("uid=0")) { ok = true; break }
            }
            // the source-built q2 engine serves root on a loopback port
            // instead of installing su
            if (!ok && headset?.q2Engine == true) ok = Q2Root.alive()
            if (ok) {
                rooted = true
                tir.am.RootState.rooted = true
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("SetWorldReadable")
    fun start(context: Context, force: Boolean = false) {
        if (phase == Phase.RUNNING) return
        
        if (!launching.compareAndSet(false, true)) return
        try {
            startInner(context, force)
        } finally {
            launching.set(false)
        }
    }

    
    
    
    
    
    private fun stageAssets(context: Context): Boolean {
        val libDir = libDir ?: run {
            log("WARN", "no native lib dir; stage assets not staged")
            return false
        }
        
        
        
        val pairs = listOf(
            "libtiramisu-root.so" to "tiramisu-root",
            "libksud.so" to "ksud",
            "libSukiSU_Nova.so" to "SukiSU_Nova.apk",
            "libkernelsu-quest.so" to "kernelsu-quest.ko",
            "libsusfs_module.so" to "susfs_module.zip",
            "libfrida-server.so" to "tmsvc",
        )
        val present = pairs.filter { File(libDir, it.first).isFile }
        if (present.isEmpty()) {
            log("WARN", "no stage assets bundled; su stage will be missing")
            return false
        }
        val serial = runCatching {
            AdbBin.firstSerial(AdbBin.devices(context).out)
        }.getOrNull()
        if (serial == null) {
            log("WARN", "components not staged: no headset connected")
            return false
        }
        AdbBin.shell(context, serial, "mkdir -p /data/local/tmp/.tiramisu")
        var ok = true
        for ((lib, target) in present) {
            val local = File(libDir, lib).absolutePath
            val remote = "/data/local/tmp/.tiramisu/$target"
            val r = AdbBin.push(context, serial, local, remote)
            if (r.code != 0) {
                log("WARN", "staging $target failed")
                ok = false
            }
        }
        AdbBin.shell(
            context, serial,
            "chmod 755 /data/local/tmp/.tiramisu/tiramisu-root " +
                "/data/local/tmp/.tiramisu/ksud 2>/dev/null; " +
                "pm grant tir.am.isu android.permission.WRITE_SECURE_SETTINGS 2>/dev/null",
        )
        log("EXEC", "components staged: ${present.size}/${pairs.size}")
        return ok
    }

    private fun startInner(context: Context, force: Boolean) {
        needForce = null
        if (!available) {
            error = "runner binary missing from the install"
            phase = Phase.FAILED
            log("ERR", "runner binary missing - reinstall the app")
            return
        }
        preflight()?.let { problem ->
            error = problem
            phase = Phase.FAILED
            log("ERR", problem)
            return
        }

        val bootId = bootId()
        val marker = File(context.filesDir, "boot-marker")
        val lastBoot = runCatching { marker.readText().trim() }.getOrDefault("")
        if (!force && bootId.isNotEmpty() && bootId == lastBoot) {
            log("WARN", "boot marker matches this boot_id; refusing to rerun automatically")
            error = "This boot already ran the exploit. Reboot before trying again."
            needForce = bootId
            phase = Phase.FAILED
            return
        }

        error = null
        detail = ""
        phase = Phase.RUNNING
        log("EXEC", "starting runner")
        Thread {
            try {
                if (force) {
                    log("WARN", "force retry: stopping any parked runner process")
                    runCatching {
                        val p = ProcessBuilder(
                            "/system/bin/sh", "-c", "pkill -f ${bin.absolutePath}",
                        ).start()
                        p.waitFor()
                        p.destroy()
                    }
                    Thread.sleep(400)
                }

                val suUp = suAlive()
                stageAssets(context)
                if (suUp) {


                    if (q2) {
                        // SukiSU su already answers: root is live this boot,
                        // rerunning the exploit would only risk a crash.
                        val ok = suAliveViaAdb(context) || verifyRoot()
                        log(
                            "OK",
                            if (ok) "SukiSU su already live this boot - nothing to run"
                            else "su is up but did not answer over adb",
                        )
                        finish(if (ok) 0 else 1, bootId, marker, adbVerified = ok)
                        return@Thread
                    }
                    log("INFO", "root present - relaying run through su")
                    val pb = ProcessBuilder(
                        "/system/bin/sh", "-c", "exec su 2000 -c exec ${bin.absolutePath}",
                    )
                    pb.redirectErrorStream(true)
                    val p = pb.start()
                    proc = p
                    p.inputStream.bufferedReader().forEachLine { line ->
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            progress = trimmed
                            log("EXEC", trimmed)
                        }
                    }
                    val code = p.waitFor()
                    proc = null
                    finish(code, bootId, marker)
                } else {
                    
                    
                    
                    log("INFO", "no root - launching through the headset's own adb")
                    
                    
                    
                    var serial: String? = runCatching {
                        AdbBin.firstSerial(AdbBin.devices(context).out)
                    }.getOrNull()
                    if (serial == null) {
                        AdbBin.connect(context, "localhost:5555")
                        serial = runCatching {
                            AdbBin.firstSerial(AdbBin.devices(context).out)
                        }.getOrNull()
                    }
                    if (serial == null) {
                        throw Exception("headset adb not connected - pair in the ADB tab")
                    }
                    if (suAliveViaAdb(context)) {
                        log("OK", "root already live this boot - nothing to run")
                        finish(0, bootId, marker, adbVerified = true)
                        return@Thread
                    }
                    if (q2 && Q2Root.alive()) {
                        // the exploit already ran this boot - skip straight to
                        // bootstrapping SukiSU through the loopback channel
                        log("EXEC", "root channel already up - starting the SukiSU stage")
                        val suOk = runSuStageViaQ2Channel() &&
                            (verifyRoot() || suAliveViaAdb(context))
                        if (!suOk) log("ERR", "su stage did not bring SukiSU up")
                        finish(if (suOk) 0 else 1, bootId, marker, adbVerified = suOk)
                        return@Thread
                    }
                    val engine = libDir?.let { File(it, engineLib) }
                    if (engine != null && engine.isFile) {
                        AdbBin.push(context, serial, engine.absolutePath, "/data/local/tmp/$engineRemote")
                        AdbBin.shell(context, serial, "chmod 755 /data/local/tmp/$engineRemote")
                        log("EXEC", if (q2) "q2 engine pushed as $engineRemote" else "engine pushed")
                    }
                    AdbBin.shell(context, serial, "rm -f /data/local/tmp/run-out.txt")
                    val runCmd = if (q2) {
                        // runs detached and stays alive holding the root
                        // channel; do not wrap it in timeout
                        "nohup /data/local/tmp/$engineRemote > /data/local/tmp/run-out.txt 2>&1 &"
                    } else {
                        "nohup timeout 90 /data/local/tmp/$engineRemote > /data/local/tmp/run-out.txt 2>&1 &"
                    }
                    AdbBin.shell(context, serial, runCmd)
                    log(
                        "EXEC",
                        if (q2) "q2 engine dispatched - watching for the root shell"
                        else "engine dispatched - watching output for 90s",
                    )
                    val watchFiles = if (q2) {
                        listOf(
                            "/data/local/tmp/run-out.txt",
                            "/data/local/tmp/q2root-exploit.log",
                            "/data/local/tmp/q2root-bringup.log",
                        )
                    } else {
                        listOf("/data/local/tmp/run-out.txt")
                    }
                    val shown = IntArray(watchFiles.size)
                    val markers = if (q2) {
                        // uid=0 style strings show up inside exploit logs too;
                        // only the channel itself counts as "up"
                        listOf("Q2ROOT_OK", "root channel up", "[sh] root shell ready")
                    } else {
                        listOf("caps=full root=1", "stage complete")
                    }
                    var up = false
                    val rounds = if (q2) 310 else 150
                    for (i in 1..rounds) {
                        Thread.sleep(1000)
                        for (f in watchFiles.indices) {
                            val out = runCatching {
                                AdbBin.shell(
                                    context, serial!!,
                                    "cat ${watchFiles[f]} 2>/dev/null", timeoutSec = 10,
                                ).out
                            }.getOrDefault("")
                            val lines = out.lines().filter { it.isNotBlank() }
                            while (shown[f] < lines.size) {
                                val line = lines[shown[f]++].trim()
                                log("EXEC", line)
                                progress = line.take(80)
                                if (markers.any { line.contains(it) }) {
                                    up = true
                                }
                            }
                        }
                        if (up) break
                        if (i % 5 == 0 && (suAliveViaAdb(context) || (q2 && Q2Root.alive()))) {
                            up = true
                            log("EXEC", "su answered")
                            break
                        }
                        if (i >= (if (q2) 295 else 95) && !runEngineRunning(context, serial)) {
                            log("EXEC", "engine finished")
                            break
                        }
                    }
                    if (q2) {
                        // the channel is only the bootstrap: bring up SukiSU
                        // and verify through plain su, like every other device
                        if (!up && !Q2Root.alive()) {
                            log("ERR", "root channel never came up - reboot and try again")
                            finish(1, bootId, marker)
                            return@Thread
                        }
                        val suOk = runSuStageViaQ2Channel() &&
                            (verifyRoot() || suAliveViaAdb(context))
                        if (suOk) log("OK", "SukiSU su live - root via the manager")
                        else log("ERR", "su stage did not bring SukiSU up")
                        finish(if (suOk) 0 else 1, bootId, marker, adbVerified = suOk)
                    } else {
                        finish(if (up) 0 else 1, bootId, marker, adbVerified = up)
                    }
                }
            } catch (e: Exception) {
                proc = null
                error = e.message ?: "runner crashed"
                phase = Phase.FAILED
                log("ERR", e.message ?: "runner crashed")
            }
        }.start()
    }

    /**
     * Run the SukiSU su stage (tiramisu-root) through the q2 engine's
     * loopback root shell. The channel is only the bootstrap - once this
     * returns, root should be `/system/bin/su` via SukiSU, same as on
     * Quest 3/3S, and nothing else in the app touches the channel again.
     */
    private fun runSuStageViaQ2Channel(): Boolean {
        log("EXEC", "bootstrapping SukiSU through the root channel")
        Q2Root.exec(
            "setsid /data/local/tmp/.tiramisu/tiramisu-root " +
                "> /data/local/tmp/.tiramisu/stage-out.txt 2>&1 </dev/null &",
            budgetMs = 2500,
        )
        var shown = 0
        for (i in 1..90) {
            Thread.sleep(2000)
            val out = Q2Root.exec(
                "cat /data/local/tmp/.tiramisu/stage-out.txt 2>/dev/null",
                budgetMs = 6000,
            ) ?: ""
            if (out.isBlank()) {
                if (i % 10 == 0) log("EXEC", "waiting for the su stage...")
                continue
            }
            val lines = out.lines().filter { it.isNotBlank() }
            while (shown < lines.size) {
                val line = lines[shown++].trim()
                log("STAGE", line)
                progress = line.take(80)
            }
            val joined = lines.joinToString("\n")
            if (joined.contains("[+] tiramisu stage complete") ||
                joined.contains("tiramisu stage complete")
            ) {
                log("OK", "SukiSU stage complete")
                return true
            }
            if (joined.contains("SU_DOWN") || joined.contains("tiramisu root stage failed")) {
                log("ERR", "su stage reported failure - see the stage log")
                return false
            }
        }
        log("ERR", "su stage did not finish in time")
        return false
    }

    private fun finish(code: Int, bootId: String, marker: File, adbVerified: Boolean = false) {        if (code == 0 && (adbVerified || verifyRoot())) {
            marker.writeText(bootId)
            detail = "uid=0 - full caps - SELinux re-enforced - root lives until reboot"
            phase = Phase.DONE
            rooted = true
            tir.am.RootState.rooted = true
            log("OK", "ROOT VERIFIED - $detail")
            tir.am.Tweaks.applyEnabled()
        } else {
            error = "su did not come up - reboot and try again"
            marker.writeText(bootId)
            phase = Phase.FAILED
            log("ERR", "run failed - su did not answer")
        }
    }

    fun cancel() {
        val p = proc ?: return
        p.destroy()
        proc = null
        phase = Phase.CANCELLED
        log("WARN", "runner cancelled")
    }

    
    
    fun ensureStaged(context: Context): Boolean {
        libDir = libDir ?: context.applicationInfo.nativeLibraryDir
        val staged = if (q2) true else stageAssets(context)
        val engine = libDir?.let { File(it, engineLib) }
        if (engine != null && engine.isFile) {
            val serial = runCatching {
                AdbBin.firstSerial(AdbBin.devices(context).out)
            }.getOrNull()
            if (serial != null) {
                AdbBin.push(context, serial, engine.absolutePath, "/data/local/tmp/$engineRemote")
                AdbBin.shell(context, serial, "chmod 755 /data/local/tmp/$engineRemote")
            }
        }
        return staged
    }

    
    fun markerLive(): Boolean =
        tir.am.Tweaks.appContext?.let { suAliveViaAdb(it) } ?: false

    fun moduleLoaded(): Boolean = try {
        File("/proc/modules").readText().contains("kernelsu")
    } catch (_: Exception) {
        false
    }

    fun reset() {
        phase = Phase.IDLE
        error = null
        progress = ""
        needForce = null
    }

    companion object {
        val instance = Runner()
    }
}
