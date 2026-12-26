package com.voxel.root.core

import android.content.Context

/** Toggles between a custom home environment and the stock Quest home. */
object CustomHome {
    private const val STOCK_PKG = "com.meta.shell.env.footprint.haven2025"
    private const val FALLBACK_PKG = "com.meta.environment.prod.nuxd"
    private const val STOCK_URI = "apk://$STOCK_PKG/assets/scene.zip"
    private const val FALLBACK_URI = "apk://$FALLBACK_PKG/assets/scene.zip"

    private val STOCK_PACKAGES = setOf(
        STOCK_PKG,
        FALLBACK_PKG,
        "com.meta.shell.env.vista.central",
        "com.oculus.environment.prod.rifthome",
    )

    private fun isEnvPackage(pkg: String): Boolean =
        pkg.contains(".environment.") ||
            pkg.contains(".env.footprint.") ||
            pkg.startsWith("com.env.")

    private fun select(uri: String): Boolean {
        val cmd = "oculuspreferences --setc environment_selected \"$uri\"; " +
            "oculuspreferences --setc environment_default \"$uri\"; " +
            "oculuspreferences --setc resolved_environment \"$uri\"; " +
            "am force-stop com.oculus.vrshell"
        return TweakEngine.runRootResult(cmd).first
    }

    fun set(context: Context, on: Boolean): Boolean {
        // Bring back home environments hidden by a Private Quest login.
        TweakEngine.runRoot(
            "pm list packages -d | grep -iE 'environ|quark|home' | cut -d: -f2 | " +
                "xargs -r -n1 pm install-existing --user 0",
        )

        val (ok, out) = TweakEngine.runRootResult("pm list packages")
        if (!ok) return false
        val packages = out.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toList()

        if (!on) {
            val uri = if (packages.contains(STOCK_PKG)) STOCK_URI else FALLBACK_URI
            return select(uri)
        }

        val custom = packages.filter { isEnvPackage(it) && it !in STOCK_PACKAGES }.sorted()
        val pick = custom.firstOrNull { it.startsWith("com.env.") || it.contains(".env.footprint.") }
            ?: custom.firstOrNull()
            ?: return false
        return select("apk://$pick/assets/scene.zip")
    }
}

// Made by dup3r
