package com.voxel.root.core

import android.content.Context
import android.content.SharedPreferences

/** App settings, stored in one private preference file. */
data class Prefs(
    val rootOnBoot: Boolean = false,
    val autoOpenManager: Boolean = true,
    val keepScreenOn: Boolean = true,
    val crashStalls: Int = 0,
    val adbPaired: Boolean = false,
    val autoUpdate: Boolean = true,
) {
    fun save(context: Context) {
        store(context).edit()
            .putBoolean("root_on_boot", rootOnBoot)
            .putBoolean("auto_open_manager", autoOpenManager)
            .putBoolean("keep_screen_on", keepScreenOn)
            .putInt("crash_stalls", crashStalls)
            .putBoolean("adb_paired", adbPaired)
            .putBoolean("auto_update", autoUpdate)
            .apply()
    }

    companion object {
        fun store(context: Context): SharedPreferences =
            context.getSharedPreferences("voxel_prefs", Context.MODE_PRIVATE)

        fun load(context: Context): Prefs {
            val p = store(context)
            return Prefs(
                rootOnBoot = p.getBoolean("root_on_boot", false),
                autoOpenManager = p.getBoolean("auto_open_manager", true),
                keepScreenOn = p.getBoolean("keep_screen_on", true),
                crashStalls = p.getInt("crash_stalls", 0),
                adbPaired = p.getBoolean("adb_paired", false),
                autoUpdate = p.getBoolean("auto_update", true),
            )
        }
    }
}

// Made by dup3r
