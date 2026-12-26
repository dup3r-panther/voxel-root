package com.rootbeergroup.rootbeer.mods

import android.content.Context
import android.content.Intent
import com.rootbeergroup.rootbeer.adb.AdbController
import com.rootbeergroup.rootbeer.core.LocalShellResult
import com.rootbeergroup.rootbeer.core.RootOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Toggleable headset customization.
 *
 * Custom SystemUX stages the bundled systemux.apk under /data/local/tmp and
 * bind-mounts it over the stock SystemUX.apk. Custom Homes selects an installed
 * custom home environment with oculuspreferences. Both switches restore the
 * stock shell and environment when turned off.
 */
object DeviceCustomization {
    private const val UX_ASSET = "systemux/systemux.apk"
    private const val UX_SRC = "/data/local/tmp/.rootbeer-ux/systemux.apk"
    private const val UX_DIR = "/data/local/tmp/.rootbeer-ux"

    private const val STOCK_ENV_PKG = "com.meta.shell.env.footprint.haven2025"
    private const val FALLBACK_ENV_PKG = "com.meta.environment.prod.nuxd"
    private const val STOCK_ENV_URI = "apk://$STOCK_ENV_PKG/assets/scene.zip"
    private const val FALLBACK_ENV_URI = "apk://$FALLBACK_ENV_PKG/assets/scene.zip"

    private val STOCK_PACKAGES = setOf(
        STOCK_ENV_PKG,
        FALLBACK_ENV_PKG,
        "com.meta.shell.env.vista.central",
        "com.oculus.environment.prod.rifthome",
    )

    private suspend fun root(
        command: String,
        adb: AdbController?,
        timeoutMs: Long = 30_000,
    ): LocalShellResult? = RootOps.runAsRoot(command, timeoutMs = timeoutMs, adb = adb)

    private fun assetText(context: Context, name: String): String? = runCatching {
        context.assets.open("scripts/$name").bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun extractUx(context: Context): File? = runCatching {
        val out = File(context.filesDir, "systemux.apk")
        if (!out.isFile || out.length() == 0L) {
            context.assets.open(UX_ASSET).use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }
        out
    }.getOrNull()

    private suspend fun stageUx(context: Context, adb: AdbController?): Boolean {
        val apk = extractUx(context) ?: return false
        if (adb != null && adb.isConnected) {
            val pushed = runCatching {
                adb.shell("mkdir -p $UX_DIR")
                adb.push(apk, UX_SRC)
                adb.shell("chmod 644 $UX_SRC")
            }.isSuccess
            if (pushed) {
                val check = root("test -s $UX_SRC && echo STAGED", adb, timeoutMs = 10_000)
                if (check?.output?.contains("STAGED") == true) return true
            }
        }
        val cmd = "mkdir -p $UX_DIR && rm -f $UX_SRC && " +
            "cp '${apk.absolutePath}' $UX_SRC && chmod 644 $UX_SRC && " +
            "(chcon u:object_r:system_file:s0 $UX_SRC 2>/dev/null || true) && " +
            "test -s $UX_SRC && echo STAGED"
        val res = root(cmd, adb)
        return res != null && res.output.contains("STAGED")
    }

    private suspend fun reloadSystemUx(context: Context, adb: AdbController?) {
        root("pkill -9 -f 'com\\.oculus\\.systemux' 2>/dev/null; true", adb, timeoutMs = 10_000)
        delay(1000L)
        val launched = withContext(Dispatchers.Main) {
            runCatching {
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory("com.oculus.intent.category.2D")
                    .setClassName(
                        "com.oculus.systemux",
                        "com.oculus.panelapp.library.LibraryActivity",
                    )
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.applicationContext.startActivity(intent)
            }.isSuccess
        }
        if (!launched) {
            root(
                "am start -a android.intent.action.MAIN " +
                    "-c com.oculus.intent.category.2D " +
                    "-n com.oculus.systemux/com.oculus.panelapp.library.LibraryActivity " +
                    ">/dev/null 2>&1",
                adb,
                timeoutMs = 10_000,
            )
        }
    }

    suspend fun setSystemUx(context: Context, adb: AdbController?, on: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (on) {
            val staged = stageUx(context, adb)
            if (!staged) return@withContext false
            val body = assetText(context, "systemux_mount.sh") ?: return@withContext false
            val res = root(body, adb)
            val mounted = res != null && res.output.contains("MOUNTED")
            if (mounted) reloadSystemUx(context, adb)
            mounted
        } else {
            val body = assetText(context, "systemux_unmount.sh") ?: return@withContext false
            val res = root(body, adb)
            val restored = res != null && res.output.contains("UNMOUNTED")
            if (restored) reloadSystemUx(context, adb)
            restored
        }
    }

    private fun isEnvPackage(pkg: String): Boolean =
        pkg.contains(".environment.") ||
            pkg.contains(".env.footprint.") ||
            pkg.startsWith("com.env.")

    private suspend fun setEnvironment(adb: AdbController?, uri: String): Boolean {
        val cmd = "oculuspreferences --setc environment_selected \"$uri\"; " +
            "oculuspreferences --setc environment_default \"$uri\"; " +
            "oculuspreferences --setc resolved_environment \"$uri\"; " +
            "am force-stop com.oculus.vrshell"
        val res = root(cmd, adb)
        return res != null && res.exitCode == 0
    }

    suspend fun setCustomHomes(adb: AdbController?, on: Boolean): Boolean = withContext(Dispatchers.IO) {
        // Re-enable home environments hidden by a Private Quest login.
        root(
            "pm list packages -d | grep -iE 'environ|quark|home' | cut -d: -f2 | " +
                "xargs -r -n1 pm install-existing --user 0",
            adb,
            15_000,
        )

        val res = root("pm list packages", adb) ?: return@withContext false
        val packages = res.output.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toList()

        if (!on) {
            val stock = if (packages.contains(STOCK_ENV_PKG)) STOCK_ENV_URI else FALLBACK_ENV_URI
            return@withContext setEnvironment(adb, stock)
        }

        val custom = packages.filter { isEnvPackage(it) && it !in STOCK_PACKAGES }.sorted()
        val pick = custom.firstOrNull { it.startsWith("com.env.") || it.contains(".env.footprint.") }
            ?: custom.firstOrNull()
            ?: return@withContext false
        setEnvironment(adb, "apk://$pick/assets/scene.zip")
    }
}
