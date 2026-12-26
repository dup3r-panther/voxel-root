package tir.am

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import tir.am.root.AdbBin
import java.io.File

/**
 * Toggleable custom SystemUX shell.
 *
 * The bundled systemux.apk is staged to /data/local/tmp/.tiramisu-ux and
 * bind-mounted over the stock SystemUX.apk. Turning the toggle off unmounts
 * it and restores the stock shell. Both paths reload SystemUX without a reboot.
 */
object SystemUx {
    const val VERSION = "1.0.0-tiramisu"
    const val PREF_MOUNTED = "systemux_mounted"
    const val PREF_VERSION = "systemux_version"

    private const val ASSET = "systemux/systemux.apk"
    private const val SRC = "/data/local/tmp/.tiramisu-ux/systemux.apk"

    private fun script(context: Context, name: String): String? = runCatching {
        context.assets.open("scripts/$name").bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun extract(context: Context): File? = runCatching {
        val out = File(context.filesDir, "systemux.apk")
        context.assets.open(ASSET).use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        out
    }.getOrNull()

    private fun stage(context: Context): Boolean {
        val local = File(context.filesDir, "systemux.apk")
        val apk = if (local.isFile && local.length() > 0L) local else extract(context)
        if (apk == null || !apk.isFile || apk.length() == 0L) return false

        val serial = runCatching { AdbBin.firstSerial(AdbBin.devices(context).out) }.getOrNull()
        if (serial != null) {
            AdbBin.shell(context, serial, "mkdir -p /data/local/tmp/.tiramisu-ux")
            val pushed = AdbBin.push(context, serial, apk.absolutePath, SRC)
            if (pushed.code == 0) {
                AdbBin.shell(context, serial, "chmod 644 $SRC")
                return true
            }
        }

        val cmd = "mkdir -p /data/local/tmp/.tiramisu-ux && rm -f $SRC && " +
            "cp '${apk.absolutePath}' $SRC && chmod 644 $SRC && " +
            "(chcon u:object_r:system_file:s0 $SRC 2>/dev/null || true) && " +
            "rm -f /data/local/tmp/.tiramisu/systemux.apk 2>/dev/null; " +
            "test -s $SRC && echo STAGED"
        val (ok, out) = Tweaks.runAsRootChecked(cmd)
        return ok && out.contains("STAGED")
    }

    private fun reload(context: Context) {
        Tweaks.runAsRoot("pkill -9 -f 'com\\.oculus\\.systemux' 2>/dev/null; true")
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).postDelayed({
            val launched = runCatching {
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory("com.oculus.intent.category.2D")
                    .setClassName(
                        "com.oculus.systemux",
                        "com.oculus.panelapp.library.LibraryActivity",
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(intent)
            }.isSuccess
            if (!launched) {
                Tweaks.runAsRoot(
                    "am start -a android.intent.action.MAIN " +
                        "-c com.oculus.intent.category.2D " +
                        "-n com.oculus.systemux/com.oculus.panelapp.library.LibraryActivity " +
                        ">/dev/null 2>&1",
                )
            }
        }, 1000L)
    }

    fun set(context: Context, on: Boolean): Boolean = if (on) {
        val mounted = stage(context) &&
            runCatching {
                val body = script(context, "systemux_mount.sh") ?: return@runCatching false
                val (ok, out) = Tweaks.runAsRootChecked(body)
                ok && out.contains("MOUNTED")
            }.getOrDefault(false)
        if (mounted) {
            context.getSharedPreferences("tiramisu_tweaks", Context.MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_MOUNTED, true)
                .putString(PREF_VERSION, VERSION)
                .apply()
            reload(context)
        }
        mounted
    } else {
        val restored = runCatching {
            val body = script(context, "systemux_unmount.sh") ?: return@runCatching false
            val (ok, out) = Tweaks.runAsRootChecked(body)
            ok && out.contains("UNMOUNTED")
        }.getOrDefault(false)
        if (restored) {
            context.getSharedPreferences("tiramisu_tweaks", Context.MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_MOUNTED, false)
                .remove(PREF_VERSION)
                .apply()
            reload(context)
        }
        restored
    }
}
