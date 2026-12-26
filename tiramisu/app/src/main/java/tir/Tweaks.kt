package tir.am

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue


object RootState {
    var rooted by mutableStateOf(false)
}

enum class TweakKind { TOGGLE, ACTION }

data class Tweak(
    val id: String,
    val label: String,
    val desc: String,
    val category: String,
    val sub: String,
    val kind: TweakKind = TweakKind.TOGGLE,
    val onCmd: String = "",
    val offCmd: String = "",
    val actionCmd: String = "",
)

data class TweakSub(val id: String, val label: String, val desc: String)

data class TweakCategory(
    val id: String,
    val label: String,
    val desc: String,
    val subs: List<TweakSub>,
)

val TWEAK_CATEGORIES: List<TweakCategory> = listOf(
    TweakCategory(
        "system", "System", "Services, privacy and device care",
        listOf(
            TweakSub("Privacy", "Meta services and captive portal", "Remote reporting and network checks"),
            TweakSub("Care", "Stability and storage", "Build spoof, persist lock, patcher cleanup"),
            TweakSub("LED", "LED effects", "The status LED on the headset"),
        ),
    ),
    TweakCategory(
        "home", "Home environment", "Panels and environments",
        listOf(
            TweakSub("Panels", "Panel scaling and limits", "How panels behave in your space"),
            TweakSub("Environments", "Installers", "Home environments"),
            TweakSub("Shell", "SystemUX shell", "Custom headset interface"),
        ),
    ),
    TweakCategory(
        "input", "Input & sensors", "Sensors and controllers",
        listOf(
            TweakSub("Sensors", "Proximity and guardian", "Keeps the headset from sleeping"),
            TweakSub("Controllers", "Gamepads and hands", "Controller requirement and tracking"),
        ),
    ),
    TweakCategory(
        "network", "Network", "ADB, USB and internet",
        listOf(
            TweakSub("ADB & USB", "Wireless ADB and USB modes", "Debugging and connection behavior"),
            TweakSub("Internet", "Connectivity blocking", "Captive portal and kill switch"),
        ),
    ),
)

private val RAINBOW_ON =
    "setsid sh /data/data/tir.am.isu/files/rainbow.sh >/dev/null 2>&1 &"

private val RAINBOW_OFF =
    "pkill -f files/rainbow.sh 2>/dev/null; " +
        "rm -f /dev/.rainbowled_running; " +
        "echo 0 > /sys/class/leds/red/brightness; " +
        "echo 0 > /sys/class/leds/green/brightness; " +
        "echo 0 > /sys/class/leds/blue/brightness"

private val NO_META_ON =
    "setsid sh /data/data/tir.am.isu/files/nometa.sh >/dev/null 2>&1 &"

private val NO_META_OFF =
    "pkill -f files/nometa.sh 2>/dev/null; " +
        "rm -f /dev/.nometa_running; " +
        "umount /system_ext/priv-app/OSUpdater/OSUpdater.apk 2>/dev/null; " +
        "umount /product/priv-app/Q4BService/Q4BService.apk 2>/dev/null; " +
        "umount /system_ext/priv-app/CompanionServer/CompanionServer.apk 2>/dev/null; " +
        "pm enable com.oculus.updater; pm enable com.oculus.nux.ota; " +
        "pm enable com.oculus.ovrmonitormetricsservice; pm enable com.oculus.devicecheckinservice; " +
        "pm enable com.oculus.bugreportuploader; pm enable com.oculus.bugreportservice; " +
        "pm enable com.meta.federatedcomputing.oculus; pm enable com.oculus.q4b.mdm; " +
        "pm enable com.oculus.q4bservice; pm enable com.oculus.companion.server; " +
        "pm enable com.oculus.panelapp.devicepairing"

val TWEAKS: List<Tweak> = listOf(

    Tweak(
        "no_meta", "No Meta",
        "Disables Meta metrics, bug-report and ads-ID packages and stops every telemetry daemon",
        "system", "Privacy",
        onCmd = NO_META_ON,
        offCmd = NO_META_OFF,
    ),
    Tweak(
        "captive_portal", "Disable Captive Portal",
        "Stops Quest from blocking WiFi networks without internet access, allowing auto-connection to any network",
        "system", "Privacy",
        onCmd = "settings put global captive_portal_detection_enabled 0; settings put global captive_portal_mode 0",
        offCmd = "settings put global captive_portal_detection_enabled 1; settings put global captive_portal_mode 1",
    ),

    Tweak(
        "spoof_build", "Spoof Build Type",
        "Spoofs build type. Userdebug can enable features such as Dogfood or ShellDebug. This will restart your device",
        "system", "Care",
        onCmd = "/data/adb/ksu/bin/resetprop ro.build.type userdebug",
        offCmd = "/data/adb/ksu/bin/resetprop ro.build.type user",
    ),
    Tweak(
        "protect_persist", "Protect Persist",
        "Locks the persist partition to read-only\nBackup is stored at /sdcard",
        "system", "Care",
        onCmd = "dd if=/dev/block/bootdevice/by-name/persist of=/sdcard/persist-backup.img bs=4M; blockdev --setro /dev/block/bootdevice/by-name/persist",
        offCmd = "blockdev --setrw /dev/block/bootdevice/by-name/persist",
    ),
    Tweak(
        "cleanup", "Services Patcher Cleanup",
        "Services patcher folder still present at /data/adb/tiramisu/services/",
        "system", "Care",
        kind = TweakKind.ACTION,
        actionCmd = "rm -rf /data/adb/tiramisu/services",
    ),
    Tweak(
        "soft_reboot", "Soft Reboot",
        "Restarts the Android framework without a full device reboot",
        "system", "Care",
        kind = TweakKind.ACTION,
        actionCmd = "setprop ctl.restart zygote",
    ),

    Tweak(
        "rainbow_led", "Rainbow LED",
        "Smoothly cycles the status LED through the full hue spectrum; survives boot via its module",
        "system", "LED",
        onCmd = RAINBOW_ON,
        offCmd = RAINBOW_OFF,
    ),

    Tweak(
        "panel_scaling", "Fixed Panel Scaling",
        "Makes panels change size with distance",
        "home", "Panels",
        onCmd = "setprop debug.oculus.forcePanelGeometry 1",
        offCmd = "setprop debug.oculus.forcePanelGeometry 0",
    ),
    Tweak(
        "infinite_panels", "Infinite Floating Panels",
        "Enables infinite floating panels",
        "home", "Panels",
        onCmd = "setprop debug.oculus.panels_limit 0",
        offCmd = "setprop debug.oculus.panels_limit 3",
    ),
    Tweak(
        "navigator_fog", "Navigator Fog",
        "Enables the fog effect in the navigator background",
        "home", "Panels",
        onCmd = "setprop debug.oculus.navigator_fog 1",
        offCmd = "setprop debug.oculus.navigator_fog 0",
    ),
    Tweak(
        "teleport", "Teleport Anywhere",
        "Teleport anywhere in the home environment",
        "home", "Panels",
        onCmd = "setprop debug.oculus.teleport 1",
        offCmd = "setprop debug.oculus.teleport 0",
    ),
    Tweak(
        "ui_switching", "UI Switching",
        "Switches between Navigator and Dock without rebooting",
        "home", "Panels",
        onCmd = "setprop debug.oculus.navigatorUI dock",
        offCmd = "setprop debug.oculus.navigatorUI navigator",
    ),

    Tweak(
        "custom_homes", "Custom Homes",
        "Switches between an installed custom home environment and the stock Quest home. On: selects your custom environment and reloads the VR shell. Off: returns to the stock environment.",
        "home", "Environments",
    ),
    Tweak(
        "home_installer", "Home Installer",
        "Installs the missing home environments (for devices without them, or that logged in with Private Quest). The build is matched to your OS version",
        "home", "Environments",
        kind = TweakKind.ACTION,
        actionCmd = "pm list packages -d | grep -iE 'environ|quark|home' | cut -d: -f2 | xargs -r -n1 pm install-existing --user 0",
    ),
    Tweak(
        "custom_systemux", "Custom SystemUX",
        "Mounts the bundled Tiramisu SystemUX shell over the stock Meta shell. On: binds the custom SystemUX and reloads it. Off: restores the stock SystemUX. No reboot needed.",
        "home", "Shell",
    ),

    Tweak(
        "proximity", "Disable Proximity Sensor",
        "Prevents the headset from waking or sleeping automatically",
        "input", "Sensors",
        onCmd = "am broadcast -a com.oculus.vrpowermanager.prox_close",
        offCmd = "am broadcast -a com.oculus.vrpowermanager.prox_open",
    ),
    Tweak(
        "guardian", "Disable Guardian",
        "Pauses the guardian boundary system",
        "input", "Sensors",
        onCmd = "setprop debug.oculus.guardian_pause 1",
        offCmd = "setprop debug.oculus.guardian_pause 0",
    ),

    Tweak(
        "gamepad", "Enable Gamepad Mode",
        "Unlocks Xbox Gamepad option in Meta settings\nComplete the tutorial in Meta Settings before messing with whitelist in UX Patcher",
        "input", "Controllers",
        onCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 2",
        offCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 0",
    ),
    Tweak(
        "multimodal", "Simultaneous Hands & Controllers",
        "Enables using hand tracking and controllers at the same time",
        "input", "Controllers",
        onCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 2",
        offCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 0",
    ),
    Tweak(
        "controller_req", "No Controller Requirement",
        "Disables need for controllers when launching VR Games",
        "input", "Controllers",
        onCmd = "oculuspreferences --set controller_requirement_enabled 0",
        offCmd = "oculuspreferences --set controller_requirement_enabled 1",
    ),

    Tweak(
        "wifi_adb", "Wireless ADB",
        "Enables connecting to ADB over Wi-Fi",
        "network", "ADB & USB",
        onCmd = "setprop persist.adb.tcp.port 5555; stop adbd; start adbd",
        offCmd = "setprop persist.adb.tcp.port -1; stop adbd; start adbd",
    ),
    Tweak(
        "usb_interceptor", "USB Interceptor",
        "Automatically enables MTP when USB is connected",
        "network", "ADB & USB",
        onCmd = "setprop persist.sys.usb.config mtp,adb",
        offCmd = "setprop persist.sys.usb.config adb",
    ),

    Tweak(
        "kill_switch", "Internet Kill Switch",
        "Blocks internet access on boot (No Root).",
        "network", "Internet",
        onCmd = "iptables -I OUTPUT -j REJECT",
        offCmd = "iptables -D OUTPUT -j REJECT",
    ),
)

object Tweaks {
    fun prefs(context: Context): android.content.SharedPreferences =
        context.getSharedPreferences("tiramisu_tweaks", Context.MODE_PRIVATE)

    fun ensureScripts(context: Context) {
        for (name in listOf("nometa.sh", "rainbow.sh")) {
            try {
                val out = java.io.File(context.filesDir, name)
                val fresh = context.assets.open("scripts/$name").use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                    out.length()
                }
                out.setExecutable(true, false)
                if (fresh == 0L) out.delete()
            } catch (_: Exception) {
            }
        }
    }

    fun enabled(prefs: android.content.SharedPreferences, id: String): Boolean =
        prefs.getBoolean(id, false)

    fun set(context: Context, tweak: Tweak, on: Boolean): Boolean {
        val ok = when (tweak.id) {
            "custom_systemux" -> SystemUx.set(context, on)
            "custom_homes" -> CustomHomes.set(context, on)
            else -> runAsRoot(if (on) tweak.onCmd else tweak.offCmd)
        }
        if (ok) {
            prefs(context).edit().putBoolean(tweak.id, on).apply()
        }
        return ok
    }

    fun applyEnabled() {
        val ctx = appContext ?: return
        Thread {
            runCatching {
                ensureScripts(ctx)
                for (tweak in TWEAKS) {
                    if (!enabled(prefs(ctx), tweak.id)) continue
                    when (tweak.id) {
                        "custom_systemux" -> SystemUx.set(ctx, true)
                        "custom_homes" -> CustomHomes.set(ctx, true)
                        else -> if (tweak.onCmd.isNotEmpty()) runAsRoot(tweak.onCmd)
                    }
                }
            }
        }.start()
    }

    fun run(context: Context, tweak: Tweak): Boolean =
        runAsRoot(tweak.actionCmd)

    
    
    @Volatile
    var appContext: Context? = null

    
    
    
    private fun rootShell(context: Context, cmd: String): Pair<Boolean, String> {
        // su first - on every headset root is SukiSU's /system/bin/su
        val serial = runCatching {
            tir.am.root.AdbBin.firstSerial(tir.am.root.AdbBin.devices(context).out)
        }.getOrNull()
        if (serial != null) {
            val b64 = android.util.Base64.encodeToString(
                cmd.toByteArray(), android.util.Base64.NO_WRAP,
            )
            val r = tir.am.root.AdbBin.shell(
                context, serial,
                "echo $b64 | base64 -d > /data/local/tmp/.tcmd; su -c 'sh /data/local/tmp/.tcmd'",
                timeoutSec = 30,
            )
            if (r.code == 0) return true to r.out
        }
        // q2 fallback: the exploit's loopback root shell, used until (or if)
        // the su stage has not come up this boot
        if (tir.am.root.Headset.detect()?.q2Engine == true) {
            val direct = tir.am.root.Q2Root.exec(cmd)
            if (direct != null) return true to direct
        }
        return false to ""
    }

    fun runAsRoot(cmd: String): Boolean {
        val ctx = appContext ?: return false
        RootState.rooted = false
        return try {
            val (ok, _) = rootShell(ctx, cmd)
            RootState.rooted = ok
            ok
        } catch (_: Throwable) {
            RootState.rooted = false
            false
        }
    }

    fun runAsRootOutput(cmd: String): String {
        val (ok, out) = runAsRootChecked(cmd)
        return if (ok) out else ""
    }

    
    fun runAsRootChecked(cmd: String): Pair<Boolean, String> {
        val ctx = appContext ?: return false to ""
        RootState.rooted = false
        return try {
            val (ok, out) = rootShell(ctx, cmd)
            RootState.rooted = ok
            ok to out
        } catch (_: Throwable) {
            RootState.rooted = false
            false to ""
        }
    }
}
