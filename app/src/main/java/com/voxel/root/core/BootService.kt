package com.voxel.root.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import java.io.File

/** Runs the root flow once after boot when "Root on boot" is on. */
class BootService : Service() {

    companion object {
        const val ACTION_RUN = "com.voxel.root.core.action.BOOT_RUN"
        private const val CHANNEL = "voxel-boot"
        private const val NOTE_ID = 7
        private const val WINDOW_MS = 25L * 60L * 1000L
        private const val STAGE = "/data/local/tmp/.tiramisu"
        private const val RUN_OUT = "/data/local/tmp/run-out.txt"
        private const val PID_FILE = "$STAGE/boot.pid"

        @Volatile
        var active = false
    }

    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var wake: PowerManager.WakeLock? = null
    private var lastKick = 0L
    private var lastToggle = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Root on boot", NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action != ACTION_RUN) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Prefs.load(this).rootOnBoot) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (active) {
            stopSelf()
            return START_NOT_STICKY
        }
        active = true
        startForeground(NOTE_ID, note("Root on boot", "preparing this boot's run"))
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voxel-root:boot").apply {
                setReferenceCounted(false)
                acquire(WINDOW_MS + 5L * 60L * 1000L)
            }
        } catch (_: Throwable) {
        }
        worker.execute { runFlow() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (wake?.isHeld == true) runCatching { wake?.release() }
        worker.shutdown()
        active = false
        super.onDestroy()
    }

    private fun note(title: String, text: String): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .build()

    private fun updateNote(title: String, text: String) {
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTE_ID, note(title, text))
        }
    }

    private fun canWriteSecure(): Boolean =
        checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    private fun wirelessOn(): Boolean = runCatching {
        Settings.Global.getInt(contentResolver, "adb_wifi_enabled", 0) == 1
    }.getOrDefault(false)

    private fun setWireless(on: Boolean) {
        runCatching {
            Settings.Global.putInt(contentResolver, "adb_wifi_enabled", if (on) 1 else 0)
        }
    }

    private fun sh(serial: String, command: String, timeoutSec: Int = 20): String =
        runCatching { AdbBinary.shell(this, serial, command, timeoutSec).out }.getOrDefault("")

    private fun suAlive(serial: String): Boolean {
        for (su in listOf("su", "/data/local/tmp/su")) {
            if (sh(serial, "$su -c id 2>/dev/null", 20).contains("uid=0")) return true
        }
        return false
    }

    private fun serial(): String? = AdbBinary.firstSerial(AdbBinary.devices(this).out)

    private fun endpoints(): List<String> {
        val out = mutableListOf("localhost:5555")
        runCatching {
            AdbBinary.mdns(this).out.lineSequence()
                .filter { it.contains("_adb-tls-connect") }
                .forEach { line ->
                    Regex("\\d+\\.\\d+\\.\\d+\\.\\d+:\\d+").findAll(line)
                        .forEach { out.add(it.value) }
                }
        }
        return out.distinct()
    }

    private fun awaitSerial(timeoutMs: Long, onStep: (String) -> Unit): String? {
        val start = SystemClock.elapsedRealtime()
        while (active && SystemClock.elapsedRealtime() - start < timeoutMs) {
            for (endpoint in endpoints()) {
                runCatching { AdbBinary.connect(this, endpoint) }
                serial()?.let { return it }
            }
            val now = SystemClock.elapsedRealtime()
            if (canWriteSecure()) {
                if (now - lastKick > 4000 && !wirelessOn()) {
                    setWireless(true)
                    lastKick = now
                    onStep("wireless debugging enabled")
                }
                if (now - lastToggle > 15000 && wirelessOn()) {
                    setWireless(false)
                    Thread.sleep(400)
                    setWireless(true)
                    lastToggle = now
                    onStep("wireless debugging toggled")
                }
            }
            Thread.sleep(1500)
        }
        return serial()
    }

    private fun recoverLink(): String? {
        runCatching { AdbBinary.killServer(this) }
        runCatching { AdbBinary.startServer(this) }
        return awaitSerial(30_000) {}
    }

    private fun runFlow() {
        val engine = RootEngine.shared
        var title = "Root on boot"
        var text = "did not start"
        var ok = false
        var line = ""
        try {
            engine.phase = EnginePhase.RUNNING
            engine.replayPrompt = null
            engine.log("EXEC", "boot root service started")
            if (!AdbBinary.present(this)) {
                text = "adb client missing from the apk"
                return
            }
            if (canWriteSecure() && !wirelessOn()) {
                setWireless(true)
                Thread.sleep(2500)
            }
            AdbBinary.startServer(this)

            updateNote("Root on boot", "waiting for wireless adb")
            line = awaitSerial(180_000) { step -> engine.log("WARN", step) } ?: ""
            if (line.isEmpty()) {
                text = "wireless adb did not come up in 3 min"
                return
            }
            engine.log("INFO", "adb connected: $line")

            if (suAlive(line)) {
                ok = true
                title = "Root active"
                text = "root is live (uid 0)"
                return
            }

            val bootId = sh(line, "cat /proc/sys/kernel/random/boot_id 2>/dev/null").trim()
            val mark = sh(line, "cat $STAGE/boot-mark 2>/dev/null").trim()
            if (bootId.isNotEmpty() && bootId == mark) {
                text = "this boot already spent its run"
                return
            }

            val q2 = Headset.detect()?.usesQ2Channel == true
            val lantern = engine.uses3140
            val engineName = when {
                q2 -> "libtiramisu-q2.so"
                lantern -> "liblantern.so"
                else -> "libtiramisu.so"
            }
            val engineLocal = File(applicationInfo.nativeLibraryDir, engineName)
            if (!engineLocal.isFile) {
                text = "engine missing from the install"
                return
            }
            val remote = when {
                q2 -> "/data/local/tmp/tiramisu-q2"
                lantern -> "/data/local/tmp/lantern-3s"
                else -> "/data/local/tmp/tiramisu"
            }
            if (lantern) engine.log("INFO", "build 4183210031400610 - using the 3140 engine")
            updateNote("Rooting", "pushing the engine")
            val pushed = AdbBinary.push(this, line, engineLocal.absolutePath, remote)
            if (pushed.code != 0) {
                text = "engine push failed"
                return
            }
            sh(line, "chmod 755 $remote")
            engine.log("EXEC", if (lantern) "3140 engine pushed" else "engine pushed")
            if (q2 || lantern) engine.ensureKit(this)

            sh(line, "cmd power set-fixed-performance-mode-enabled true 2>/dev/null")
            var quiet = false
            for (i in 0 until 12) {
                val load = sh(line, "cat /proc/loadavg 2>/dev/null").trim()
                    .split(" ").firstOrNull()?.toDoubleOrNull()
                if (load == null || load <= 1.5) {
                    quiet = true
                    break
                }
                if (!active) return
                Thread.sleep(700)
            }
            engine.log("INFO", if (quiet) "preflight done - device quiet" else "preflight timed out - running anyway")

            updateNote("Rooting", "starting the engine")
            sh(line, "rm -f $RUN_OUT $PID_FILE 2>/dev/null")
            val runCmd = if (lantern) {
                "exec timeout 300 $remote run \"$STAGE/lantern-stage.sh\""
            } else {
                "exec $remote"
            }
            val launch = "nohup setsid /system/bin/sh -c 'echo ${'$'}${'$'} > $PID_FILE; " +
                "$runCmd' </dev/null > $RUN_OUT 2>&1 & echo LAUNCHED"
            var pid = ""
            for (attempt in 0 until 2) {
                if (!active) return
                val reply = sh(line, launch, 20)
                engine.log("EXEC", "launch attempt ${attempt + 1}: ${reply.trim().lineSequence().firstOrNull() ?: ""}")
                for (i in 0 until 10) {
                    Thread.sleep(300)
                    pid = sh(line, "cat $PID_FILE 2>/dev/null").trim()
                    if (pid.isNotEmpty()) break
                }
                if (pid.isNotEmpty()) break
            }
            if (pid.isEmpty()) engine.log("WARN", "engine pid not confirmed - watching anyway")
            if (bootId.isNotEmpty()) sh(line, "echo $bootId > $STAGE/boot-mark 2>/dev/null")

            val started = SystemClock.elapsedRealtime()
            var dead = 0
            var shown = 0
            var stageKicked = false
            while (active && SystemClock.elapsedRealtime() - started < WINDOW_MS) {
                Thread.sleep(7500)
                if (q2 && !stageKicked && Q2Channel.alive()) {
                    stageKicked = true
                    engine.log("EXEC", "root channel up - starting the SukiSU su stage")
                    Q2Channel.exec(
                        "setsid $STAGE/tiramisu-root > $STAGE/stage-out.txt 2>&1 </dev/null &",
                    )
                }
                if (suAlive(line)) {
                    ok = true
                    break
                }
                val out = sh(line, "cat $RUN_OUT 2>/dev/null")
                val lines = out.lineSequence().filter { it.isNotBlank() }.toList()
                while (shown < lines.size) {
                    engine.log("EXEC", lines[shown].trim())
                    shown++
                }
                if (out.isEmpty()) {
                    dead++
                    if (dead >= 3) {
                        dead = 0
                        engine.log("WARN", "adb link lost - reconnecting")
                        recoverLink()?.let { line = it }
                    }
                } else {
                    dead = 0
                }
                if (pid.isNotEmpty()) {
                    val gone = sh(line, "test -d /proc/$pid 2>/dev/null || echo GONE").contains("GONE")
                    if (gone) {
                        Thread.sleep(1200)
                        if (suAlive(line)) {
                            ok = true
                            break
                        }
                        val stillGone = sh(line, "test -d /proc/$pid 2>/dev/null || echo GONE").contains("GONE")
                        if (stillGone) break
                    }
                }
                val secs = (SystemClock.elapsedRealtime() - started) / 1000
                updateNote("Rooting", "waiting for root ${secs / 60}m ${secs % 60}s")
            }
            if (!ok) {
                recoverLink()?.let { line = it }
                ok = line.isNotEmpty() && suAlive(line)
            }
            if (ok) {
                title = "Root active"
                text = "root is live (uid 0)"
            } else {
                title = "No root this boot"
                text = sh(line, "tail -n 3 $RUN_OUT 2>/dev/null").trim()
                    .ifEmpty { "the engine exited before root" }
            }
        } catch (t: Throwable) {
            text = "error: $t"
        } finally {
            runCatching {
                if (line.isNotEmpty()) sh(line, "cmd power set-fixed-performance-mode-enabled false 2>/dev/null")
            }
            if (ok) {
                engine.phase = EnginePhase.READY
                engine.headline = "uid=0 - full caps - SELinux re-enforced - root lives until reboot"
                engine.rooted = true
                engine.log("OK", "boot root: $text")
                runCatching {
                    engine.libDir = applicationInfo.nativeLibraryDir
                    TweakEngine.applyEnabled(this)
                }
            } else {
                if (engine.phase == EnginePhase.RUNNING) {
                    engine.phase = EnginePhase.FAILED
                    engine.error = text
                }
                engine.log("ERR", "boot root: $text")
            }
            updateNote(title, text)
            active = false
            stopSelf()
        }
    }
}

// Made by dup3r
