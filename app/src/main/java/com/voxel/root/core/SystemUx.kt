package com.voxel.root.core

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.io.File

/** Toggles the bundled Voxel Root SystemUX shell over the stock Meta shell. */
object SystemUx {
    const val VERSION = "2.1.1"

    private const val REMOTE_DIR = "/data/local/tmp/.voxel-ux"
    private const val REMOTE_APK = "$REMOTE_DIR/systemux.apk"

    private fun assetText(context: Context, name: String): String? = runCatching {
        context.assets.open("scripts/$name").bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun extract(context: Context): File? = runCatching {
        val out = File(context.filesDir, "systemux.apk")
        context.assets.open("systemux/systemux.apk").use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        if (out.length() > 0L) out else null
    }.getOrNull()

    private fun stage(context: Context): Boolean {
        val apk = extract(context) ?: return false
        val serial = runCatching {
            AdbBinary.firstSerial(AdbBinary.devices(context).out)
        }.getOrNull()
        if (serial != null) {
            AdbBinary.shell(context, serial, "mkdir -p $REMOTE_DIR")
            val pushed = AdbBinary.push(context, serial, apk.absolutePath, REMOTE_APK)
            if (pushed.code == 0) {
                AdbBinary.shell(context, serial, "chmod 644 $REMOTE_APK")
                return true
            }
        }
        val cmd = "mkdir -p $REMOTE_DIR && rm -f $REMOTE_APK && " +
            "cp '${apk.absolutePath}' $REMOTE_APK && chmod 644 $REMOTE_APK && " +
            "(chcon u:object_r:system_file:s0 $REMOTE_APK 2>/dev/null || true) && " +
            "test -s $REMOTE_APK && echo STAGED"
        val (ok, out) = TweakEngine.runRootResult(cmd)
        return ok && out.contains("STAGED")
    }

    private fun reloadShell(context: Context) {
        TweakEngine.runRoot("pkill -9 -f 'com\\.oculus\\.systemux' 2>/dev/null; true")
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
                TweakEngine.runRoot(
                    "am start -a android.intent.action.MAIN " +
                        "-c com.oculus.intent.category.2D " +
                        "-n com.oculus.systemux/com.oculus.panelapp.library.LibraryActivity " +
                        ">/dev/null 2>&1",
                )
            }
        }, 1000L)
    }

    fun set(context: Context, on: Boolean): Boolean {
        if (on) {
            val mounted = stage(context) && runCatching {
                val body = assetText(context, "systemux_mount.sh") ?: return@runCatching false
                val (ok, out) = TweakEngine.runRootResult(body)
                ok && out.contains("MOUNTED")
            }.getOrDefault(false)
            if (mounted) reloadShell(context)
            return mounted
        }
        val restored = runCatching {
            val body = assetText(context, "systemux_unmount.sh") ?: return@runCatching false
            val (ok, out) = TweakEngine.runRootResult(body)
            ok && out.contains("UNMOUNTED")
        }.getOrDefault(false)
        if (restored) reloadShell(context)
        return restored
    }
}

// Made by dup3r
