package com.voxel.root.core

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voxel.root.VoxelApp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Watches for target processes and injects armed Frida scripts with the
 * bundled frida-inject (run as root). "All games" follows the foreground app;
 * a fixed target rides that package and re-injects when it restarts.
 */
object ScriptInjector {

    private const val INJECTOR = "/data/local/tmp/.voxel/frida-inject"

    private val started = AtomicBoolean(false)
    private val stamp = SimpleDateFormat("HH:mm:ss", Locale.US)

    var running by mutableStateOf(false)
    var liveCount by mutableStateOf(0)
    val events = mutableStateListOf<LogEntry>()

    private val sessions = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
    private val failed = ConcurrentHashMap<String, MutableSet<Int>>()

    @Volatile
    private var staged = false

    private val skipPackages = setOf(
        "com.android.systemui",
        "com.oculus.systemux",
        "com.oculus.vrshell",
        "com.oculus.home",
        "com.oculus.pixelcast",
        "com.android.settings",
    )

    private fun log(tag: String, text: String) {
        synchronized(events) {
            events.add(LogEntry(stamp.format(Date()), tag, text))
            while (events.size > 120) events.removeAt(0)
        }
        LogStore.append(tag, "script: $text")
    }

    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        Thread({
            running = true
            log("INFO", "script injector started")
            while (started.get()) {
                try {
                    tick()
                } catch (e: Exception) {
                    log("ERR", "injector: ${e.message ?: "crashed"}")
                }
                try {
                    Thread.sleep(2000)
                } catch (_: InterruptedException) {
                    break
                }
            }
            running = false
            log("WARN", "script injector stopped")
        }, "voxel-scripts").start()
    }

    private fun injectable(context: Context, pkg: String): Boolean {
        if (pkg == context.packageName || pkg in skipPackages) return false
        return runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            info.category == ApplicationInfo.CATEGORY_GAME ||
                (info.sourceDir ?: "").startsWith("/data/app")
        }.getOrDefault(false)
    }

    private fun stageInjector(context: Context): Boolean {
        val lib = File(context.applicationInfo.nativeLibraryDir, "libfrida-inject.so")
        if (!lib.isFile) {
            log("ERR", "frida-inject missing from the install - reinstall the app")
            return true
        }
        val serial = runCatching {
            AdbBinary.firstSerial(AdbBinary.devices(context).out)
        }.getOrNull()
        if (serial != null) {
            AdbBinary.shell(context, serial, "mkdir -p /data/local/tmp/.voxel")
            val r = AdbBinary.push(context, serial, lib.absolutePath, INJECTOR)
            if (r.code == 0) {
                AdbBinary.shell(context, serial, "chmod 755 $INJECTOR")
                log("EXEC", "frida-inject staged")
                return true
            }
        }
        val ok = TweakEngine.runRoot(
            "mkdir -p /data/local/tmp/.voxel && cp '${lib.absolutePath}' $INJECTOR && chmod 755 $INJECTOR",
        )
        if (ok) log("EXEC", "frida-inject staged over su")
        return ok
    }

    private fun stopSessions(script: FridaScript, held: ConcurrentHashMap<String, Int>) {
        for (pkg in held.keys) {
            TweakEngine.runRoot("pkill -f '${script.fileName}' 2>/dev/null")
            log("WARN", "stopped ${script.name} ($pkg)")
        }
    }

    private fun inject(script: FridaScript, pkg: String, pid: Int, held: ConcurrentHashMap<String, Int>) {
        val context = runCatching { VoxelApp.appContext }.getOrNull() ?: return
        if (failed[script.id]?.contains(pid) == true) return
        val file = ScriptStore.payload(context, script)
        if (!file.isFile) return
        val ok = TweakEngine.runRoot(
            "setsid $INJECTOR -p $pid -s '${file.absolutePath}' -i </dev/null >/dev/null 2>&1 &",
        )
        if (ok) {
            held[pkg] = pid
            failed.remove(script.id)
            log("OK", "${script.name} -> $pkg (pid $pid)")
        } else {
            failed.getOrPut(script.id) { ConcurrentHashMap.newKeySet() }.add(pid)
            log("ERR", "${script.name} -> $pkg failed (pid $pid)")
        }
    }

    private fun disarmAll() {
        if (sessions.isEmpty()) return
        val context = runCatching { VoxelApp.appContext }.getOrNull()
        for ((id, held) in sessions.toList()) {
            val script = ScriptStore.scripts.firstOrNull { it.id == id }
            if (script != null) stopSessions(script, held)
            sessions.remove(id)
            failed.remove(id)
        }
        liveCount = 0
    }

    private fun tick() {
        val context = runCatching { VoxelApp.appContext }.getOrNull() ?: return
        val armed = ScriptStore.armed()
        if (armed.isEmpty()) {
            disarmAll()
            return
        }
        if (!staged) staged = stageInjector(context)
        if (!staged) return

        val packages = linkedSetOf<String>()
        for (script in armed) if (!script.allGames) packages.add(script.target)
        for (held in sessions.values) packages.addAll(held.keys)

        val probe = buildString {
            append("echo ==PIDS==; ")
            for (pkg in packages) append("echo \"$pkg \$(pidof $pkg)\"; ")
            append("echo ==FG==; ")
            append("dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity|mResumedActivity' | head -2")
        }
        val out = TweakEngine.output(probe)
        if (out.isBlank()) return

        val pids = HashMap<String, List<Int>>()
        var foreground: String? = null
        var section = ""
        for (raw in out.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("==PIDS==") -> section = "PIDS"
                line.startsWith("==FG==") -> section = "FG"
                section == "PIDS" && line.isNotEmpty() -> {
                    val split = line.indexOf(' ')
                    if (split > 0) {
                        val pkg = line.take(split)
                        val ids = line.drop(split + 1).trim().split(Regex("\\s+"))
                            .mapNotNull { it.toIntOrNull() }
                        pids[pkg] = ids
                    }
                }
                section == "FG" && foreground == null -> {
                    foreground = Regex("u(?:\\d+|r)\\s+([A-Za-z0-9._]+)/").find(line)
                        ?.groupValues?.get(1)
                }
            }
        }

        for (script in armed) {
            val held = sessions.getOrPut(script.id) { ConcurrentHashMap() }
            if (script.allGames) {
                for ((pkg, pid) in held.toList()) {
                    if (pids[pkg]?.contains(pid) != true) {
                        held.remove(pkg)
                        failed[script.id]?.remove(pid)
                    }
                }
                val pkg = foreground ?: continue
                if (held.containsKey(pkg)) continue
                if (!injectable(context, pkg)) continue
                val pid = pids[pkg]?.firstOrNull() ?: continue
                inject(script, pkg, pid, held)
            } else {
                val wanted = pids[script.target]?.firstOrNull()
                val current = held.entries.firstOrNull()
                when {
                    wanted == null -> if (current != null) {
                        stopSessions(script, held)
                        held.clear()
                    }
                    current != null && current.key == script.target && current.value == wanted -> {}
                    else -> {
                        if (current != null) stopSessions(script, held)
                        held.clear()
                        inject(script, script.target, wanted, held)
                    }
                }
            }
        }

        val armedIds = armed.map { it.id }.toSet()
        for ((id, held) in sessions.toList()) {
            if (id in armedIds) continue
            val script = ScriptStore.scripts.firstOrNull { it.id == id }
            if (script != null) stopSessions(script, held)
            sessions.remove(id)
            failed.remove(id)
        }
        liveCount = sessions.values.sumOf { it.size }
    }
}

// Made by dup3r
