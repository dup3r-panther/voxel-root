package tir.am

import android.content.Context
import android.content.SharedPreferences


data class TiramisuSettings(
    val rootOnBoot: Boolean = false,
    val autoOpenManager: Boolean = true,
    val keepScreenOn: Boolean = true,
    val crashStalls: Int = 0,
    val frida: Boolean = false,
) {
    fun save(context: Context) {
        prefs(context).edit()
            .putBoolean("root_on_boot", rootOnBoot)
            .putBoolean("auto_open_manager", autoOpenManager)
            .putBoolean("keep_screen_on", keepScreenOn)
            .putInt("crash_stalls", crashStalls)
            .putBoolean("frida", frida)
            .apply()
    }

    companion object {
        fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences("tiramisu_settings", Context.MODE_PRIVATE)

        fun load(context: Context): TiramisuSettings {
            val p = prefs(context)
            return TiramisuSettings(
                rootOnBoot = p.getBoolean("root_on_boot", false),
                autoOpenManager = p.getBoolean("auto_open_manager", true),
                keepScreenOn = p.getBoolean("keep_screen_on", true),
                crashStalls = p.getInt("crash_stalls", 0),
                frida = p.getBoolean("frida", false),
            )
        }
    }
}
