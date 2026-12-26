package tir.am.root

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
import tir.am.TiramisuSettings
import java.io.File

class BootRootService : Service() {

    companion object {
        const val ACTION_RUN = "tir.am.root.action.BOOT_RUN"
        private const val CHANNEL = "boot-root"
        private const val NOTE_ID = 42
        private const val WINDOW_MS = 25L * 60L * 1000L
        private const val STAGE = "/data/local/tmp/.tiramisu"
        private const val RUN_OUT = "/data/local/tmp/run-out.txt"
        private const val PID_FILE = "$STAGE/boot.pid"

        @Volatile
        var active = false
    }

    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var wake: PowerManager.WakeLock? = null
    private var lastKick = 0L
    private var lastToggle = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "root on boot", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action != ACTION_RUN) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!TiramisuSettings.load(this).rootOnBoot) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (active) {
            stopSelf()
            return START_NOT_STICKY
        }
        active = true
        startForeground(NOTE_ID, note("root on boot", "preparing this boot's run"))
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tiramisu:boot").apply {
                setReferenceCounted(false)
                acquire(WINDOW_MS + 5L * 60L * 1000L)
            }
        } catch (_: Throwable) {
        }
        io.execute { run() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (wake?.isHeld == true) {
            runCatching { wake?.release() }
        }
        io.shutdown()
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

    private fun sh(serial: String, cmd: String, timeoutSec: Int = 20): String =
        runCatching {
            AdbBin.shell(this, serial, cmd, timeoutSec = timeoutSec).out
        }.getOrDefault("")

    private fun suAlive(serial: String): Boolean {
        for (su in listOf("su", "/data/local/tmp/su")) {
            if (sh(serial, "$su -c id 2>/dev/null", 20).contains("uid=0")) return true
        }
        return false
    }

    private fun serialAfterConnect(): String? {
        val devs = AdbBin.devices(this).out
        return AdbBin.firstSerial(devs)
    }

    private fun connectEndpoints(): List<String> {
        val eps = mutableListOf("localhost:5555")
        runCatching {
            val mdns = AdbBin.mdnsServices(this).out
            mdns.lineSequence()
                .filter { it.contains("_adb-tls-connect") }
                .forEach { line ->
                    Regex("\\d+\\.\\d+\\.\\d+\\.\\d+:\\d+").findAll(line)
                        .forEach { eps.add(it.value) }
                }
        }
        return eps.distinct()
    }

    private fun awaitSerial(timeoutMs: Long, onProgress: (String) -> Unit): String? {
        val started = SystemClock.elapsedRealtime()
        while (active && SystemClock.elapsedRealtime() - started < timeoutMs) {
            for (ep in connectEndpoints()) {
                runCatching { AdbBin.connect(this, ep) }
                val serial = serialAfterConnect()
                if (serial != null) return serial
            }
            val now = SystemClock.elapsedRealtime()
            if (canWriteSecure()) {
                if (now - lastKick > 4000 && !wirelessOn()) {
                    setWireless(true)
                    lastKick = now
                    onProgress("wireless debugging re-enabled")
                }
                if (now - lastToggle > 15000 && wirelessOn()) {
                    setWireless(false)
                    Thread.sleep(400)
                    setWireless(true)
                    lastToggle = now
                    onProgress("wireless debugging toggled")
                }
            }
            Thread.sleep(1500)
        }
        return serialAfterConnect()
    }

    private fun recoverLink(): String? {
        runCatching { AdbBin.killServer(this) }
        runCatching { AdbBin.startServer(this) }
        return awaitSerial(30_000) { }
    }

    private fun run() {
        val r = Runner.instance
        var title = "root on boot"
        var text = "did not start"
        var ok = false
        var serial = ""
        try {
            r.phase = Runner.Phase.RUNNING
            r.needForce = null
            r.log("EXEC", "boot root service started")
            if (!AdbBin.present(this)) {
                text = "adb client missing from the apk"
                return
            }
            if (canWriteSecure() && !wirelessOn()) {
                setWireless(true)
                Thread.sleep(2500)
            }
            AdbBin.startServer(this)

            updateNote("root on boot", "waiting for wireless adb")
            serial = awaitSerial(180_000) { p -> r.log("WARN", p) } ?: ""
            if (serial.isEmpty()) {
                text = "wireless adb did not come up in 3 min"
                return
            }
            r.log("INFO", "adb connected: $serial")

            if (suAlive(serial)) {
                ok = true
                title = "root active"
                text = "root is live (uid 0)"
                return
            }

            val bootId = sh(serial, "cat /proc/sys/kernel/random/boot_id 2>/dev/null").trim()
            val mark = sh(serial, "cat $STAGE/boot-mark 2>/dev/null").trim()
            if (bootId.isNotEmpty() && bootId == mark) {
                text = "this boot already spent its run"
                return
            }

            val q2 = tir.am.root.Headset.detect()?.q2Engine == true
            val engine = File(
                applicationInfo.nativeLibraryDir,
                if (q2) "libtiramisu-q2.so" else "libtiramisu.so",
            )
            if (!engine.isFile) {
                text = "engine missing from the install"
                return
            }
            val remote = if (q2) "/data/local/tmp/tiramisu-q2" else "/data/local/tmp/tiramisu"
            updateNote("rooting", "pushing the engine")
            val pushed = runCatching {
                AdbBin.push(this, serial, engine.absolutePath, remote)
            }.isSuccess
            if (!pushed) {
                text = "engine push failed"
                return
            }
            sh(serial, "chmod 755 $remote")
            r.log("EXEC", "engine pushed")
            if (q2) {
                // the q2 exploit stages nothing itself: push the su kit
                // (tiramisu-root, ksud, manager, module) for the bootstrap
                Runner.instance.ensureStaged(this)
            }

            sh(serial, "cmd power set-fixed-performance-mode-enabled true 2>/dev/null")
            var quiet = false
            for (i in 0 until 12) {
                val load = sh(serial, "cat /proc/loadavg 2>/dev/null")
                    .trim()
                    .split(" ")
                    .firstOrNull()
                    ?.toDoubleOrNull()
                if (load == null || load <= 1.5) {
                    quiet = true
                    break
                }
                if (!active) return
                Thread.sleep(700)
            }
            r.log("INFO", if (quiet) "preflight done - device quiet" else "preflight timed out - running anyway")

            updateNote("rooting", "starting the engine")
            sh(serial, "rm -f $RUN_OUT $PID_FILE 2>/dev/null")
            val launch =
                "nohup setsid /system/bin/sh -c 'echo ${'$'}${'$'} > $PID_FILE; " +
                    "exec $remote' </dev/null > $RUN_OUT 2>&1 & echo LAUNCHED"
            var pid = ""
            for (attempt in 0 until 2) {
                if (!active) return
                val reply = sh(serial, launch, 20)
                r.log("EXEC", "launch attempt ${attempt + 1}: ${reply.trim().lineSequence().firstOrNull() ?: ""}")
                for (i in 0 until 10) {
                    Thread.sleep(300)
                    pid = sh(serial, "cat $PID_FILE 2>/dev/null").trim()
                    if (pid.isNotEmpty()) break
                }
                if (pid.isNotEmpty()) break
            }
            if (pid.isEmpty()) r.log("WARN", "engine pid not confirmed - watching anyway")
            if (bootId.isNotEmpty()) {
                sh(serial, "echo $bootId > $STAGE/boot-mark 2>/dev/null")
            }

            val started = SystemClock.elapsedRealtime()
            var dead = 0
            var shown = 0
            var stageKicked = false
            while (active && SystemClock.elapsedRealtime() - started < WINDOW_MS) {
                Thread.sleep(7500)
                if (q2 && !stageKicked && Q2Root.alive()) {
                    // exploit landed - the channel only bootstraps SukiSU;
                    // success is still judged by su answering below
                    stageKicked = true
                    r.log("EXEC", "root channel up - starting the SukiSU su stage")
                    Q2Root.exec(
                        "setsid /data/local/tmp/.tiramisu/tiramisu-root " +
                            "> /data/local/tmp/.tiramisu/stage-out.txt 2>&1 </dev/null &",
                    )
                }
                if (suAlive(serial)) {
                    ok = true
                    break
                }
                val out = sh(serial, "cat $RUN_OUT 2>/dev/null")
                val lines = out.lineSequence().filter { it.isNotBlank() }.toList()
                while (shown < lines.size) {
                    r.log("EXEC", lines[shown].trim())
                    shown++
                }
                if (out.isEmpty()) {
                    dead++
                    if (dead >= 3) {
                        dead = 0
                        r.log("WARN", "adb link lost - reconnecting")
                        recoverLink()?.let { serial = it }
                    }
                } else {
                    dead = 0
                }
                if (pid.isNotEmpty()) {
                    val gone = sh(serial, "test -d /proc/$pid 2>/dev/null || echo GONE").contains("GONE")
                    if (gone) {
                        Thread.sleep(1200)
                        if (suAlive(serial)) {
                            ok = true
                            break
                        }
                        val goneAgain =
                            sh(serial, "test -d /proc/$pid 2>/dev/null || echo GONE").contains("GONE")
                        if (goneAgain) {
                            break
                        }
                    }
                }
                val secs = (SystemClock.elapsedRealtime() - started) / 1000
                updateNote("rooting", "waiting for root ${secs / 60}m ${secs % 60}s")
            }
            if (!ok) {
                recoverLink()?.let { serial = it }
                ok = serial.isNotEmpty() && suAlive(serial)
            }
            if (ok) {
                title = "root active"
                text = "root is live (uid 0)"
            } else {
                title = "no root this boot"
                text = sh(serial ?: "", "tail -n 3 $RUN_OUT 2>/dev/null").trim()
                    .ifEmpty { "the engine exited before root" }
            }
        } catch (t: Throwable) {
            text = "error: $t"
        } finally {
            runCatching {
                if (serial != null) {
                    sh(serial, "cmd power set-fixed-performance-mode-enabled false 2>/dev/null")
                }
            }
            if (ok) {
                r.phase = Runner.Phase.DONE
                r.detail = "uid=0 - full caps - SELinux re-enforced - root lives until reboot"
                r.rooted = true
                tir.am.RootState.rooted = true
            } else if (r.phase == Runner.Phase.RUNNING) {
                r.phase = Runner.Phase.FAILED
                r.error = text
            }
            r.log(if (ok) "OK" else "ERR", "boot root: $text")
            updateNote(title, text)
            active = false
            stopSelf()
        }
    }
}
