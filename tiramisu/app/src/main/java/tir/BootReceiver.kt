package tir.am

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import tir.am.root.BootRootService
import java.io.File

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val settings = TiramisuSettings.load(context)
        if (!settings.rootOnBoot) return
        val pending = File(context.filesDir, "run-pending")
        val runStart = File(context.filesDir, "run-start")
        val lastRunStart = if (runStart.exists())
            runStart.readText().trim().toLongOrNull() ?: 0L else 0L
        val now = System.currentTimeMillis()
        if (pending.exists() || lastRunStart in 1..(now - CRASH_WINDOW_MS)) {
            pending.delete()
            runStart.delete()
            var updated = settings.copy(crashStalls = settings.crashStalls + 1)
            if (updated.crashStalls >= CRASH_STALLS_BEFORE_OFF) {
                updated = updated.copy(rootOnBoot = false, crashStalls = 0)
            }
            updated.save(context)
            if (updated.crashStalls >= CRASH_STALLS_BEFORE_OFF - 1 && !updated.rootOnBoot) return
        } else if (settings.crashStalls != 0) {
            settings.copy(crashStalls = 0).save(context)
        }
        try {
            val svc = Intent(context, BootRootService::class.java)
                .setAction(BootRootService.ACTION_RUN)
            context.startForegroundService(svc)
        } catch (_: Throwable) {
            runCatching {
                context.startService(
                    Intent(context, BootRootService::class.java)
                        .setAction(BootRootService.ACTION_RUN)
                )
            }
        }
    }

    companion object {
        private const val CRASH_WINDOW_MS = 90_000L
        private const val CRASH_STALLS_BEFORE_OFF = 3
    }
}
