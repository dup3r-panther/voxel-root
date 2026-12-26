package tir.am

import android.content.Context

/**
 * Toggleable custom home environment.
 *
 * On: enable any disabled home/environment packages, pick an installed custom
 * home environment and point the VR shell at it with oculuspreferences.
 * Off: restore the stock environment and reload the VR shell.
 */
object CustomHomes {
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

    private fun isEnvPackage(pkg: String): Boolean =
        pkg.contains(".environment.") ||
            pkg.contains(".env.footprint.") ||
            pkg.startsWith("com.env.")

    private fun setEnvironment(uri: String): Boolean {
        val cmd = "oculuspreferences --setc environment_selected \"$uri\"; " +
            "oculuspreferences --setc environment_default \"$uri\"; " +
            "oculuspreferences --setc resolved_environment \"$uri\"; " +
            "am force-stop com.oculus.vrshell"
        val (ok, _) = Tweaks.runAsRootChecked(cmd)
        return ok
    }

    fun set(context: Context, on: Boolean): Boolean {
        // Re-enable home environments hidden by a Private Quest login.
        Tweaks.runAsRoot(
            "pm list packages -d | grep -iE 'environ|quark|home' | cut -d: -f2 | " +
                "xargs -r -n1 pm install-existing --user 0",
        )

        val (ok, out) = Tweaks.runAsRootChecked("pm list packages")
        if (!ok) return false
        val packages = out.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toList()

        if (!on) {
            val stock = if (packages.contains(STOCK_ENV_PKG)) STOCK_ENV_URI else FALLBACK_ENV_URI
            return setEnvironment(stock)
        }

        val custom = packages.filter { isEnvPackage(it) && it !in STOCK_PACKAGES }.sorted()
        val pick = custom.firstOrNull { it.startsWith("com.env.") || it.contains(".env.footprint.") }
            ?: custom.firstOrNull()
            ?: return false
        return setEnvironment("apk://$pick/assets/scene.zip")
    }
}
