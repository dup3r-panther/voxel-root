package com.voxel.root.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/** Starts the boot-time root service after boot, unless the last run crashed. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = Prefs.load(context)
        if (!prefs.rootOnBoot) return

        val pending = File(context.filesDir, "run-pending")
        val runStart = File(context.filesDir, "run-start")
        val lastStart = if (runStart.exists()) runStart.readText().trim().toLongOrNull() ?: 0L else 0L
        val now = System.currentTimeMillis()

        var current = prefs
        if (pending.exists() || lastStart in 1..(now - CRASH_WINDOW_MS)) {
            pending.delete()
            runStart.delete()
            current = prefs.copy(crashStalls = prefs.crashStalls + 1)
            if (current.crashStalls >= STALLS_BEFORE_OFF) {
                current = current.copy(rootOnBoot = false, crashStalls = 0)
            }
            current.save(context)
            if (!current.rootOnBoot) return
        } else if (prefs.crashStalls != 0) {
            current = prefs.copy(crashStalls = 0)
            current.save(context)
        }

        val service = Intent(context, BootService::class.java).setAction(BootService.ACTION_RUN)
        try {
            context.startForegroundService(service)
        } catch (_: Throwable) {
            runCatching { context.startService(service) }
        }
    }

    companion object {
        private const val CRASH_WINDOW_MS = 90_000L
        private const val STALLS_BEFORE_OFF = 3
    }
}

// Made by dup3r
