package com.voxel.root.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voxel.root.VoxelApp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class LogEntry(val time: String, val tag: String, val text: String)

enum class EnginePhase { IDLE, RUNNING, READY, FAILED, STOPPED }

/**
 * The root flow: checks the device, pushes the bundled engine over adb,
 * launches it, follows its output and verifies that `su` answers as uid 0.
 * Root lives until the next reboot.
 */
class RootEngine {

    var phase by mutableStateOf(EnginePhase.IDLE)
    var rooted by mutableStateOf(false)
    var headline by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var replayPrompt by mutableStateOf<String?>(null)
    val logs = mutableStateListOf<LogEntry>()

    var libDir: String? = null

    @Volatile
    private var child: Process? = null
    private val starting = AtomicBoolean(false)
    private val probing = AtomicBoolean(false)
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val stageDir = "/data/local/tmp/.tiramisu"

    val device: Headset? get() = Headset.detect()

    /** Quest 3S on Horizon OS build 4183210031400610 needs the 3140 (lantern) engine. */
    val uses3140: Boolean
        get() = device == Headset.QUEST_3S && Build.VERSION.INCREMENTAL == "4183210031400610"

    private val q2: Boolean get() = device?.usesQ2Channel == true
    private val engineName: String
        get() = when {
            q2 -> "libtiramisu-q2.so"
            uses3140 -> "liblantern.so"
            else -> "libtiramisu.so"
        }
    private val engineRemoteName: String
        get() = when {
            q2 -> "tiramisu-q2"
            uses3140 -> "lantern-3s"
            else -> "tiramisu"
        }
    private val engineRemotePath: String get() = "/data/local/tmp/$engineRemoteName"

    val engineFile: File
        get() {
            val bundled = libDir?.let { File(it, engineName) }
            if (bundled != null && bundled.isFile && bundled.canExecute()) return bundled
            return File(engineRemotePath)
        }

    val available: Boolean get() = engineFile.isFile && engineFile.canExecute()

    fun log(tag: String, text: String) {
        logs.add(LogEntry(clock.format(Date()), tag, text))
        if (logs.size > 600) logs.removeRange(0, 200)
        LogStore.append(tag, text)
    }

    /** Loads the saved log file into the panel so earlier runs stay visible. */
    fun loadSaved(context: Context) {
        if (logs.isNotEmpty()) return
        val saved = runCatching { LogStore.readTail(context) }.getOrDefault(emptyList())
        if (saved.isNotEmpty()) logs.addAll(saved)
    }

    /**
     * After an app close or headset reboot cut a run short, adds the last
     * engine output lines from the device so the log shows how it ended.
     */
    fun recoverLastRun(context: Context) {
        val flag = File(context.filesDir, "run.active")
        if (!flag.isFile) return
        flag.delete()
        log("WARN", "the last root run did not finish in the app (app closed or headset rebooted)")
        val serial = runCatching {
            AdbBinary.firstSerial(AdbBinary.devices(context).out)
        }.getOrNull() ?: return
        val tail = runCatching {
            AdbBinary.shell(
                context, serial, "tail -n 4 /data/local/tmp/run-out.txt 2>/dev/null",
                timeoutSec = 10,
            ).out
        }.getOrDefault("")
        val existing = runCatching { LogStore.file(context).readText() }.getOrDefault("")
        for (raw in tail.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || existing.contains(line)) continue
            log("EXEC", line)
        }
    }

    fun preflight(): String? {
        val kernel = System.getProperty("os.version") ?: ""
        val headset = device ?: return "unsupported device '${android.os.Build.DEVICE}'"
        return if (headset.usesQ2Channel) {
            if (!kernel.startsWith("4.19.")) "the q2 engine needs a 4.19 kernel (found '$kernel')" else null
        } else {
            if (!kernel.startsWith("5.10.")) "unexpected kernel '$kernel' - this engine needs 5.10" else null
        }
    }

    fun bootId(): String = runCatching {
        File("/proc/sys/kernel/random/boot_id").readText().trim()
    }.getOrDefault("")

    fun suAlive(): Boolean = try {
        var ok = false
        for (su in listOf("su", "/data/local/tmp/su")) {
            val p = ProcessBuilder("/system/bin/sh", "-c", "$su -c id").start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            p.destroy()
            if (out.contains("uid=0")) {
                ok = true
                break
            }
        }
        ok
    } catch (_: Exception) {
        false
    }

    fun suOverAdb(context: Context): Boolean = try {
        val serial = AdbBinary.firstSerial(AdbBinary.devices(context).out) ?: return false
        var ok = false
        for (su in listOf("su", "/data/local/tmp/su")) {
            val r = AdbBinary.shell(context, serial, "$su -c id", timeoutSec = 20)
            if (r.out.contains("uid=0")) {
                ok = true
                break
            }
        }
        ok
    } catch (_: Exception) {
        false
    }

    fun verifyRoot(): Boolean = try {
        var ok = suAlive()
        if (!ok && q2) ok = Q2Channel.alive()
        if (ok) rooted = true
        ok
    } catch (_: Exception) {
        false
    }

    /** Looks for a root that is already live this boot and applies saved tweaks. */
    fun checkLive(context: Context? = null) {
        if (phase == EnginePhase.RUNNING || !probing.compareAndSet(false, true)) return
        Thread {
            try {
                val ok = verifyRoot() ||
                    (context != null && suOverAdb(context)) ||
                    (q2 && Q2Channel.alive())
                if (ok && phase != EnginePhase.RUNNING) {
                    if (phase != EnginePhase.READY) {
                        phase = EnginePhase.READY
                        log("OK", "root is live for this boot - nothing to run")
                        log("EXEC", "verified: su -c id -> uid=0")
                        log("INFO", "a reboot clears root; running twice in one boot can crash VR")
                    }
                    rooted = true
                    val app = runCatching { VoxelApp.appContext }.getOrNull()
                    if (app != null) TweakEngine.applyEnabled(app)
                }
            } finally {
                probing.set(false)
            }
        }.start()
    }

    @SuppressLint("SetWorldReadable")
    fun start(context: Context, force: Boolean = false) {
        if (phase == EnginePhase.RUNNING) return
        if (!starting.compareAndSet(false, true)) return
        try {
            runFlow(context.applicationContext, force)
        } finally {
            starting.set(false)
        }
    }

    private fun runFlow(context: Context, force: Boolean) {
        replayPrompt = null
        if (!available) {
            error = "engine binary is missing from this install"
            phase = EnginePhase.FAILED
            log("ERR", error.orEmpty())
            return
        }
        preflight()?.let { problem ->
            error = problem
            phase = EnginePhase.FAILED
            log("ERR", problem)
            return
        }
        val boot = bootId()
        val marker = File(context.filesDir, "boot.marker")
        val last = runCatching { marker.readText().trim() }.getOrDefault("")
        if (!force && boot.isNotEmpty() && boot == last) {
            log("WARN", "this boot already ran the exploit")
            error = "This boot already ran the exploit. Reboot before trying again."
            replayPrompt = boot
            phase = EnginePhase.FAILED
            return
        }
        error = null
        headline = ""
        phase = EnginePhase.RUNNING
        log("EXEC", "starting the root engine")
        if (uses3140) log("INFO", "build 4183210031400610 - using the 3140 engine")

        Thread {
            try {
                if (force) {
                    log("WARN", "force retry: stopping any parked engine process")
                    runCatching {
                        val p = ProcessBuilder(
                            "/system/bin/sh", "-c", "pkill -f ${engineFile.absolutePath}",
                        ).start()
                        p.waitFor()
                        p.destroy()
                    }
                    Thread.sleep(400)
                }

                val alreadyRoot = suAlive()
                stageKit(context)
                if (alreadyRoot) {
                    if (q2) {
                        val ok = suOverAdb(context) || verifyRoot()
                        log("OK", if (ok) "SukiSU su is already live for this boot" else "su did not answer over adb")
                        finish(if (ok) 0 else 1, boot, marker, adbVerified = ok)
                        return@Thread
                    }
                    log("INFO", "root present - relaying the run through su")
                    val pb = ProcessBuilder(
                        "/system/bin/sh", "-c", "exec su 2000 -c exec ${engineFile.absolutePath}",
                    )
                    pb.redirectErrorStream(true)
                    val p = pb.start()
                    child = p
                    p.inputStream.bufferedReader().forEachLine { line ->
                        val text = line.trim()
                        if (text.isNotEmpty()) {
                            headline = text.take(80)
                            log("EXEC", text)
                        }
                    }
                    val code = p.waitFor()
                    child = null
                    finish(code, boot, marker)
                } else {
                    log("INFO", "no root yet - using the headset's own adb")
                    var serial = runCatching {
                        AdbBinary.firstSerial(AdbBinary.devices(context).out)
                    }.getOrNull()
                    if (serial == null) {
                        AdbBinary.connect(context, "localhost:5555")
                        serial = runCatching {
                            AdbBinary.firstSerial(AdbBinary.devices(context).out)
                        }.getOrNull()
                    }
                    if (serial == null) {
                        throw Exception("headset adb is not connected - pair in the ADB tab")
                    }
                    if (suOverAdb(context)) {
                        log("OK", "root is already live for this boot - nothing to run")
                        finish(0, boot, marker, adbVerified = true)
                        return@Thread
                    }
                    if (q2 && Q2Channel.alive()) {
                        log("EXEC", "root channel already up - starting the SukiSU stage")
                        val ok = runStageOverQ2() && (verifyRoot() || suOverAdb(context))
                        if (!ok) log("ERR", "su stage did not bring SukiSU up")
                        finish(if (ok) 0 else 1, boot, marker, adbVerified = ok)
                        return@Thread
                    }

                    val local = libDir?.let { File(it, engineName) }
                    if (local != null && local.isFile) {
                        AdbBinary.push(context, serial, local.absolutePath, engineRemotePath)
                        AdbBinary.shell(context, serial, "chmod 755 $engineRemotePath")
                        log(
                            "EXEC",
                            when {
                                q2 -> "q2 engine pushed as $engineRemoteName"
                                uses3140 -> "3140 engine pushed as $engineRemoteName"
                                else -> "engine pushed"
                            },
                        )
                    }
                    AdbBinary.shell(context, serial, "rm -f /data/local/tmp/run-out.txt")
                    val launch = when {
                        q2 -> "nohup $engineRemotePath > /data/local/tmp/run-out.txt 2>&1 &"
                        uses3140 -> "nohup env KN_ITER=150000 timeout 600 $engineRemotePath run " +
                            "'$stageDir/lantern-stage.sh' > /data/local/tmp/run-out.txt 2>&1 &"
                        else -> "nohup timeout 90 $engineRemotePath > /data/local/tmp/run-out.txt 2>&1 &"
                    }
                    AdbBinary.shell(context, serial, launch)
                    runCatching {
                        File(context.filesDir, "run.active").writeText(engineRemoteName)
                    }
                    log(
                        "EXEC",
                        when {
                            q2 -> "q2 engine dispatched - watching for the root shell"
                            uses3140 -> "3140 engine dispatched - watching output for 600s"
                            else -> "engine dispatched - watching output for 90s"
                        },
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
                    val markers = when {
                        q2 -> listOf("Q2ROOT_OK", "root channel up", "[sh] root shell ready")
                        uses3140 -> listOf("tiramisu stage complete")
                        else -> listOf("caps=full root=1", "stage complete")
                    }
                    val deadMarkers = if (uses3140) listOf(
                        "no UAF hit", "TARGET_MISMATCH", "BUILD_MISMATCH",
                        "base calibration failed", "slide rejected",
                        "trace event id probe failed", "reuseport socket setup failed",
                    ) else emptyList()
                    var up = false
                    var failedRun = false
                    var deadLine: String? = null
                    val rounds = when {
                        q2 -> 310
                        uses3140 -> 600
                        else -> 150
                    }
                    val s = serial
                    for (round in 1..rounds) {
                        Thread.sleep(1000)
                        for (index in watchFiles.indices) {
                            val out = runCatching {
                                AdbBinary.shell(
                                    context, s,
                                    "cat ${watchFiles[index]} 2>/dev/null",
                                    timeoutSec = 10,
                                ).out
                            }.getOrDefault("")
                            val lines = out.lines().filter { it.isNotBlank() }
                            while (shown[index] < lines.size) {
                                val line = lines[shown[index]++].trim()
                                log("EXEC", line)
                                headline = line.take(80)
                                if (markers.any { line.contains(it) }) up = true
                                if (deadMarkers.any { line.contains(it) }) {
                                    failedRun = true
                                    deadLine = line
                                }
                            }
                        }
                        if (up || failedRun) break
                        if (round % 5 == 0 && (suOverAdb(context) || (q2 && Q2Channel.alive()))) {
                            up = true
                            log("EXEC", "su answered")
                            break
                        }
                        if (round >= (when { q2 -> 295; uses3140 -> 590; else -> 95 }) &&
                            !engineRunning(context, s)
                        ) {
                            log("EXEC", "engine finished")
                            break
                        }
                    }

                    if (q2) {
                        if (!up && !Q2Channel.alive()) {
                            log("ERR", "root channel never came up - reboot and try again")
                            finish(1, boot, marker)
                            return@Thread
                        }
                        val ok = runStageOverQ2() && (verifyRoot() || suOverAdb(context))
                        if (ok) log("OK", "SukiSU su is live - root through the manager")
                        else log("ERR", "su stage did not bring SukiSU up")
                        finish(if (ok) 0 else 1, boot, marker, adbVerified = ok)
                    } else {
                        finish(if (up) 0 else 1, boot, marker, adbVerified = up, reason = deadLine)
                    }
                }
            } catch (e: Exception) {
                child = null
                error = e.message ?: "engine crashed"
                phase = EnginePhase.FAILED
                log("ERR", error.orEmpty())
            }
        }.start()
    }

    private fun engineRunning(context: Context, serial: String): Boolean = runCatching {
        val r = AdbBinary.shell(context, serial, "pgrep -c ${engineRemoteName}", timeoutSec = 10)
        (r.out.trim().toIntOrNull() ?: 0) > 0
    }.getOrDefault(true)

    private fun runStageOverQ2(): Boolean {
        log("EXEC", "bootstrapping SukiSU through the root channel")
        Q2Channel.exec(
            "setsid $stageDir/tiramisu-root > $stageDir/stage-out.txt 2>&1 </dev/null &",
            budgetMs = 2500,
        )
        var shown = 0
        for (round in 1..90) {
            Thread.sleep(2000)
            val out = Q2Channel.exec(
                "cat $stageDir/stage-out.txt 2>/dev/null",
                budgetMs = 6000,
            ) ?: ""
            if (out.isBlank()) {
                if (round % 10 == 0) log("EXEC", "waiting for the su stage...")
                continue
            }
            val lines = out.lines().filter { it.isNotBlank() }
            while (shown < lines.size) {
                val line = lines[shown++].trim()
                log("STAGE", line)
                headline = line.take(80)
            }
            val joined = lines.joinToString("\n")
            if (joined.contains("tiramisu stage complete")) {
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

    private fun finish(
        code: Int,
        boot: String,
        marker: File,
        adbVerified: Boolean = false,
        reason: String? = null,
    ) {
        runCatching { File(VoxelApp.appContext.filesDir, "run.active").delete() }
        if (code == 0 && (adbVerified || verifyRoot())) {
            marker.writeText(boot)
            headline = "uid=0 - full caps - SELinux re-enforced - root lives until reboot"
            phase = EnginePhase.READY
            rooted = true
            log("OK", "ROOT VERIFIED - $headline")
            val app = runCatching { VoxelApp.appContext }.getOrNull()
            if (app != null) TweakEngine.applyEnabled(app)
        } else if (uses3140) {
            // The 3140 reuseport chain exits cleanly when the race is lost and
            // leaves nothing behind, so another run in the same boot is safe.
            error = reason?.let { "engine stopped: $it" } ?: "su did not come up - try again"
            phase = EnginePhase.FAILED
            log("ERR", reason ?: "run failed - su did not answer")
        } else {
            error = "su did not come up - reboot and try again"
            marker.writeText(boot)
            phase = EnginePhase.FAILED
            log("ERR", "run failed - su did not answer")
        }
    }

    private fun stageKit(context: Context): Boolean {
        val dir = libDir ?: run {
            log("WARN", "no native lib dir - kit not staged")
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
        val present = pairs.filter { File(dir, it.first).isFile }
        if (present.isEmpty()) {
            log("WARN", "no kit assets bundled; the su stage will be missing")
            return false
        }
        val serial = runCatching {
            AdbBinary.firstSerial(AdbBinary.devices(context).out)
        }.getOrNull()
        if (serial == null) {
            log("WARN", "kit not staged: no headset connected")
            return false
        }
        AdbBinary.shell(context, serial, "mkdir -p $stageDir")
        var ok = true
        for ((lib, target) in present) {
            val local = File(dir, lib).absolutePath
            val r = AdbBinary.push(context, serial, local, "$stageDir/$target")
            if (r.code != 0) {
                log("WARN", "staging $target failed")
                ok = false
            }
        }
        if (uses3140) {
            val script = File(context.filesDir, "lantern-stage.sh")
            runCatching {
                script.writeText(LANTERN_STAGE_SCRIPT)
                script.setExecutable(true, false)
            }
            val r = AdbBinary.push(context, serial, script.absolutePath, "$stageDir/lantern-stage.sh")
            if (r.code != 0) {
                log("WARN", "staging lantern-stage.sh failed")
                ok = false
            }
        }
        AdbBinary.shell(
            context, serial,
            "chmod 755 $stageDir/tiramisu-root $stageDir/ksud $stageDir/lantern-stage.sh 2>/dev/null; " +
                "pm grant com.voxel.root android.permission.WRITE_SECURE_SETTINGS 2>/dev/null",
        )
        log("EXEC", "kit staged: ${present.size}/${pairs.size}")
        return ok
    }

    /** Pushes the su kit again (used by the boot service on q2 headsets). */
    fun ensureKit(context: Context): Boolean {
        libDir = libDir ?: context.applicationInfo.nativeLibraryDir
        return stageKit(context)
    }

    fun cancel() {
        val p = child ?: return
        p.destroy()
        child = null
        phase = EnginePhase.STOPPED
        log("WARN", "run cancelled")
    }

    fun reset() {
        phase = EnginePhase.IDLE
        error = null
        headline = ""
        replayPrompt = null
    }

    companion object {
        val shared = RootEngine()

        /** Runs the su stage with the root cred that the 3140 engine hands to its command. */
        private val LANTERN_STAGE_SCRIPT = """#!/system/bin/sh
p=${'$'}${'$'}
for f in /sys/fs/cgroup/uid_0/cgroup.procs /sys/fs/cgroup/cgroup.procs /dev/cpuset/uid_0/cgroup.procs /dev/cpuctl/uid_0/cgroup.procs /dev/stune/uid_0/cgroup.procs /acct/uid_0/cgroup.procs; do
  echo "${'$'}p" > "${'$'}f" 2>/dev/null && break
done
export PATH=/product/bin:/apex/com.android.runtime/bin:/apex/com.android.art/bin:/system_ext/bin:/system/bin:/system/xbin:/odm/bin:/vendor/bin:/vendor/xbin
export TIRAMISU_STAGE_DIR=/data/local/tmp/.tiramisu
export TIRAMISU_KMI=android12-5.10
S=/data/local/tmp/.tiramisu/tiramisu-root
if command -v nsenter >/dev/null 2>&1; then
  nsenter -t 1 -m -- "${'$'}S"
  rc=${'$'}?
  [ "${'$'}rc" -eq 127 ] || exit "${'$'}rc"
fi
exec "${'$'}S"
"""
    }
}

// Made by dup3r
