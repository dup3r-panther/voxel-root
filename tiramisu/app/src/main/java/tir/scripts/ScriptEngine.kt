package tir.am.scripts

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import tir.am.root.AdbBin
import tir.am.ui.LogLine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Watches the headset for target apps and injects the armed Frida scripts
 * into them with the bundled frida-inject (run as root). A script is armed
 * when both the script toggle and (if it sits in one) its category toggle
 * are on.
 *
 * A script bound to a package rides that package's current process and is
 * re-injected when the game restarts. A script set to "All games" follows
 * the foreground app and keeps every session it opens until it is toggled
 * off or the process dies.
 */
object ScriptEngine {

    private val started = AtomicBoolean(false)
    @Volatile private var worker: Thread? = null
    @Volatile private var appContext: Context? = null

    /** Set once the watch loop is alive. */
    val running = mutableStateOf(false)

    /** Number of script sessions currently injected and alive. */
    val liveCount = mutableStateOf(0)

    val events = mutableStateListOf<LogLine>()

    private val stamp = SimpleDateFormat("HH:mm:ss", Locale.US)

    /** scriptId -> (package -> pid) sessions that are currently injected. */
    private val live = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()

    /** scriptId -> pids that failed to inject; avoids retry spam. */
    private val failedFor = ConcurrentHashMap<String, MutableSet<Int>>()

    @Volatile private var staged = false

    private const val INJECTOR_REMOTE = "/data/local/tmp/.tiramisu/frida-inject"

    /** Packages "All games" never targets. */
    private val SKIP_PACKAGES = setOf(
        "com.android.systemui",
        "com.oculus.systemux",
        "com.oculus.vrshell",
        "com.oculus.home",
        "com.oculus.pixelcast",
        "com.android.settings",
    )

    fun start(context: Context) {
        appContext = context.applicationContext
        if (!started.compareAndSet(false, true)) return
        worker = Thread({
            running.value = true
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
            running.value = false
            log("WARN", "script injector stopped")
        }, "script-engine")
        worker?.start()
    }

    private fun log(tag: String, message: String) {
        synchronized(events) {
            events.add(LogLine(stamp.format(Date()), tag, message))
            while (events.size > 150) events.removeAt(0)
        }
    }

    /** What "All games" is allowed to hit: user-installed apps and games. */
    private fun injectableTarget(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName || pkg in SKIP_PACKAGES) return false
        return runCatching {
            val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
            ai.category == ApplicationInfo.CATEGORY_GAME ||
                (ai.sourceDir ?: "").startsWith("/data/app")
        }.getOrDefault(false)
    }

    private fun stageInjector(ctx: Context): Boolean {
        val lib = File(ctx.applicationInfo.nativeLibraryDir, "libfrida-inject.so")
        if (!lib.isFile) {
            log("ERR", "frida-inject missing from the install - reinstall the app")
            return true // permanent; stop retrying
        }
        val serial = runCatching {
            AdbBin.firstSerial(AdbBin.devices(ctx).out)
        }.getOrNull()
        if (serial != null) {
            AdbBin.shell(ctx, serial, "mkdir -p /data/local/tmp/.tiramisu")
            val r = AdbBin.push(ctx, serial, lib.absolutePath, INJECTOR_REMOTE)
            if (r.code == 0) {
                AdbBin.shell(ctx, serial, "chmod 755 $INJECTOR_REMOTE")
                log("EXEC", "frida-inject staged")
                return true
            }
        }
        // no adb (or push failed): copy it over as root instead
        val ok = tir.am.Tweaks.runAsRoot(
            "mkdir -p /data/local/tmp/.tiramisu && cp '${lib.absolutePath}' $INJECTOR_REMOTE && chmod 755 $INJECTOR_REMOTE",
        )
        if (ok) log("EXEC", "frida-inject staged over su")
        return ok
    }

    private fun killSessions(entry: ScriptEntry, sessions: ConcurrentHashMap<String, Int>) {
        for ((pkg, _) in sessions) {
            tir.am.Tweaks.runAsRoot("pkill -f '${entry.fileName}' 2>/dev/null")
            log("WARN", "stopped ${entry.name} (${pkg})")
        }
    }

    /**
     * One probe round: batch pid + foreground lookups into a single root
     * shell, then reconcile the injection sessions with what should run.
     */
    private fun tick() {
        val ctx = appContext ?: return
        val armed = Scripts.effective()

        if (armed.isEmpty()) {
            disarmAll("everything is toggled off")
            return
        }
        if (!staged) staged = stageInjector(ctx)
        if (!staged) return // no root + no adb yet; retry next round

        // probe every package we may care about: fixed targets plus
        // packages "All games" scripts already hold sessions in
        val pkgs = linkedSetOf<String>()
        for (e in armed) if (!e.targetAll) pkgs.add(e.target)
        for (sessions in live.values) pkgs.addAll(sessions.keys)

        val probe = buildString {
            append("echo ==PIDS==; ")
            for (p in pkgs) append("echo \"$p \$(pidof $p)\"; ")
            append("echo ==FG==; ")
            append(
                "dumpsys activity activities 2>/dev/null | " +
                    "grep -E 'topResumedActivity|mResumedActivity' | head -2",
            )
        }
        val out = tir.am.Tweaks.runAsRootOutput(probe)
        if (out.isBlank()) return // no root (yet)

        val pidOf = HashMap<String, List<Int>>()
        var fgPkg: String? = null
        var section = ""
        for (raw in out.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("==PIDS==") -> section = "PIDS"
                line.startsWith("==FG==") -> section = "FG"
                section == "PIDS" && line.isNotEmpty() -> {
                    val sp = line.indexOf(' ')
                    if (sp > 0) {
                        val pkg = line.take(sp)
                        val pids = line.drop(sp + 1).trim().split(Regex("\\s+"))
                            .mapNotNull { it.toIntOrNull() }
                        pidOf[pkg] = pids
                    }
                }
                section == "FG" && fgPkg == null -> {
                    fgPkg = Regex("u(?:\\d+|r)\\s+([A-Za-z0-9._]+)/").find(line)
                        ?.groupValues?.get(1)
                }
            }
        }

        // 1. per-armed-script reconciliation
        for (entry in armed) {
            val sessions = live.getOrPut(entry.id) { ConcurrentHashMap() }
            val alivePids = pidOf[entry.target]
            if (entry.targetAll) {
                // drop sessions whose process is gone
                for ((pkg, pid) in sessions.toList()) {
                    if (pidOf[pkg]?.contains(pid) != true) {
                        sessions.remove(pkg)
                        failedFor[entry.id]?.remove(pid)
                    }
                }
                // open a session in the foreground app when there is none
                val pkg = fgPkg ?: continue
                if (sessions.containsKey(pkg)) continue
                if (!injectableTarget(ctx, pkg)) continue
                val pid = pidOf[pkg]?.firstOrNull() ?: continue
                inject(entry, pkg, pid, sessions)
            } else {
                val wanted = alivePids?.firstOrNull()
                val (curPkg, curPid) = sessions.entries.firstOrNull()?.toPair()
                    ?: ("" to -1)
                when {
                    wanted == null -> if (curPkg.isNotEmpty()) {
                        killSessions(entry, sessions)
                        sessions.clear()
                    }
                    curPkg == entry.target && curPid == wanted -> {}
                    else -> {
                        if (curPkg.isNotEmpty()) killSessions(entry, sessions)
                        sessions.clear()
                        inject(entry, entry.target, wanted, sessions)
                    }
                }
            }
        }

        // 2. scripts that disappeared from the armed set (toggle, category
        //    off, deleted, retargeted) get their sessions killed
        val armedIds = armed.map { it.id }.toSet()
        for ((id, sessions) in live.toList()) {
            if (armedIds.contains(id)) continue
            val entry = Scripts.byId(id)
            if (entry != null) {
                killSessions(entry, sessions)
            }
            live.remove(id)
            failedFor.remove(id)
        }

        liveCount.value = live.values.sumOf { it.size }
    }

    private fun inject(
        entry: ScriptEntry,
        pkg: String,
        pid: Int,
        sessions: ConcurrentHashMap<String, Int>,
    ) {
        val ctx = appContext ?: return
        val fails = failedFor[entry.id]
        if (fails != null && fails.contains(pid)) return
        val file = Scripts.scriptFile(ctx, entry)
        if (!file.isFile) return
        val ok = tir.am.Tweaks.runAsRoot(
            "setsid $INJECTOR_REMOTE -p $pid -s '${file.absolutePath}' -i " +
                "</dev/null >/dev/null 2>&1 &",
        )
        if (ok) {
            sessions[pkg] = pid
            failedFor.remove(entry.id)
            log("OK", "${entry.name} -> $pkg (pid $pid)")
        } else {
            failedFor.getOrPut(entry.id) { ConcurrentHashMap.newKeySet() }.add(pid)
            log("ERR", "${entry.name} -> $pkg failed (pid $pid)")
        }
    }

    private fun disarmAll(reason: String) {
        if (live.isEmpty()) return
        for ((id, sessions) in live.toList()) {
            val entry = Scripts.byId(id)
            if (entry != null) killSessions(entry, sessions)
        }
        live.clear()
        failedFor.clear()
        liveCount.value = 0
    }
}
