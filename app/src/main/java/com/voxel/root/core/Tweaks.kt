package com.voxel.root.core

import android.content.Context
import com.voxel.root.VoxelApp
import java.io.File

enum class TweakKind { TOGGLE, ACTION }

data class Tweak(
    val id: String,
    val label: String,
    val desc: String,
    val category: String,
    val group: String,
    val kind: TweakKind = TweakKind.TOGGLE,
    val onCmd: String = "",
    val offCmd: String = "",
    val actionCmd: String = "",
)

data class TweakGroup(val name: String, val blurb: String)

data class TweakCategory(
    val id: String,
    val label: String,
    val blurb: String,
    val groups: List<TweakGroup>,
)

val TWEAK_CATEGORIES: List<TweakCategory> = listOf(
    TweakCategory(
        "system", "System", "Services, privacy and device care",
        listOf(
            TweakGroup("Privacy", "Meta services and captive portal"),
            TweakGroup("Care", "Stability and storage"),
            TweakGroup("LED", "The status LED on the headset"),
        ),
    ),
    TweakCategory(
        "home", "Home", "Panels, environments and the shell",
        listOf(
            TweakGroup("Panels", "How panels behave in your space"),
            TweakGroup("Environments", "Home environments"),
            TweakGroup("Shell", "Custom headset interface"),
        ),
    ),
    TweakCategory(
        "input", "Input", "Sensors and controllers",
        listOf(
            TweakGroup("Sensors", "Proximity and guardian"),
            TweakGroup("Controllers", "Gamepads and hands"),
        ),
    ),
    TweakCategory(
        "network", "Network", "ADB, USB and internet",
        listOf(
            TweakGroup("ADB & USB", "Debugging and connection behavior"),
            TweakGroup("Internet", "Connectivity blocking"),
        ),
    ),
)

private const val APP_FILES = "/data/data/com.voxel.root/files"

private const val RAINBOW_ON = "setsid sh $APP_FILES/rainbow.sh >/dev/null 2>&1 &"

private const val RAINBOW_OFF =
    "pkill -f files/rainbow.sh 2>/dev/null; rm -f /dev/.rainbowled_running; " +
        "echo 0 > /sys/class/leds/red/brightness; " +
        "echo 0 > /sys/class/leds/green/brightness; " +
        "echo 0 > /sys/class/leds/blue/brightness"

private const val NO_META_ON = "setsid sh $APP_FILES/nometa.sh >/dev/null 2>&1 &"

private const val NO_META_OFF =
    "pkill -f files/nometa.sh 2>/dev/null; rm -f /dev/.nometa_running; " +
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
        onCmd = NO_META_ON, offCmd = NO_META_OFF,
    ),
    Tweak(
        "captive_portal", "Disable Captive Portal",
        "Lets the headset join WiFi networks without internet access and connect to them automatically",
        "system", "Privacy",
        onCmd = "settings put global captive_portal_detection_enabled 0; settings put global captive_portal_mode 0",
        offCmd = "settings put global captive_portal_detection_enabled 1; settings put global captive_portal_mode 1",
    ),
    Tweak(
        "spoof_build", "Spoof Build Type",
        "Sets the build type to userdebug so features like Dogfood or ShellDebug open. This restarts the headset",
        "system", "Care",
        onCmd = "/data/adb/ksu/bin/resetprop ro.build.type userdebug",
        offCmd = "/data/adb/ksu/bin/resetprop ro.build.type user",
    ),
    Tweak(
        "protect_persist", "Protect Persist",
        "Locks the persist partition to read-only. A backup is saved to /sdcard",
        "system", "Care",
        onCmd = "dd if=/dev/block/bootdevice/by-name/persist of=/sdcard/persist-backup.img bs=4M; " +
            "blockdev --setro /dev/block/bootdevice/by-name/persist",
        offCmd = "blockdev --setrw /dev/block/bootdevice/by-name/persist",
    ),
    Tweak(
        "cleanup", "Services Patcher Cleanup",
        "Removes the old services patcher folder at /data/adb/tiramisu/services/",
        "system", "Care",
        kind = TweakKind.ACTION,
        actionCmd = "rm -rf /data/adb/tiramisu/services",
    ),
    Tweak(
        "soft_reboot", "Soft Reboot",
        "Restarts the Android framework without a full headset reboot",
        "system", "Care",
        kind = TweakKind.ACTION,
        actionCmd = "setprop ctl.restart zygote",
    ),
    Tweak(
        "rainbow_led", "Rainbow LED",
        "Cycles the status LED through the full color range",
        "system", "LED",
        onCmd = RAINBOW_ON, offCmd = RAINBOW_OFF,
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
        "Lets you teleport anywhere in the home environment",
        "home", "Panels",
        onCmd = "setprop debug.oculus.teleport 1",
        offCmd = "setprop debug.oculus.teleport 0",
    ),
    Tweak(
        "ui_switching", "UI Switching",
        "Switches between Navigator and Dock without a reboot",
        "home", "Panels",
        onCmd = "setprop debug.oculus.navigatorUI dock",
        offCmd = "setprop debug.oculus.navigatorUI navigator",
    ),
    Tweak(
        "custom_homes", "Custom Homes",
        "On: selects your installed custom home environment and reloads the VR shell. " +
            "Off: returns to the stock environment.",
        "home", "Environments",
    ),
    Tweak(
        "home_installer", "Home Installer",
        "Re-enables home environments that are missing or hidden, for example after a Private Quest login",
        "home", "Environments",
        kind = TweakKind.ACTION,
        actionCmd = "pm list packages -d | grep -iE 'environ|quark|home' | cut -d: -f2 | " +
            "xargs -r -n1 pm install-existing --user 0",
    ),
    Tweak(
        "custom_systemux", "Custom SystemUX",
        "On: mounts the bundled Voxel Root shell over the stock Meta shell and reloads it. " +
            "Off: restores the stock shell. No reboot needed.",
        "home", "Shell",
    ),
    Tweak(
        "proximity", "Disable Proximity Sensor",
        "Stops the headset from waking or sleeping by itself",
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
        "Unlocks the Xbox Gamepad option in Meta settings",
        "input", "Controllers",
        onCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 2",
        offCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 0",
    ),
    Tweak(
        "multimodal", "Hands & Controllers Together",
        "Enables hand tracking and controllers at the same time",
        "input", "Controllers",
        onCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 2",
        offCmd = "oculuspreferences --set multimodal_hands_and_controllers_enabled 0",
    ),
    Tweak(
        "controller_req", "No Controller Requirement",
        "Stops VR games from asking for controllers",
        "input", "Controllers",
        onCmd = "oculuspreferences --set controller_requirement_enabled 0",
        offCmd = "oculuspreferences --set controller_requirement_enabled 1",
    ),
    Tweak(
        "wifi_adb", "Wireless ADB",
        "Opens ADB over Wi-Fi on port 5555",
        "network", "ADB & USB",
        onCmd = "setprop persist.adb.tcp.port 5555; stop adbd; start adbd",
        offCmd = "setprop persist.adb.tcp.port -1; stop adbd; start adbd",
    ),
    Tweak(
        "usb_interceptor", "USB Interceptor",
        "Turns on MTP when USB is connected",
        "network", "ADB & USB",
        onCmd = "setprop persist.sys.usb.config mtp,adb",
        offCmd = "setprop persist.sys.usb.config adb",
    ),
    Tweak(
        "kill_switch", "Internet Kill Switch",
        "Blocks internet access until the rule is removed",
        "network", "Internet",
        onCmd = "iptables -I OUTPUT -j REJECT",
        offCmd = "iptables -D OUTPUT -j REJECT",
    ),
)

object TweakEngine {

    fun store(context: Context) =
        context.getSharedPreferences("voxel_root_tweaks", Context.MODE_PRIVATE)

    fun ensureScripts(context: Context) {
        for (name in listOf("nometa.sh", "rainbow.sh")) {
            runCatching {
                val out = File(context.filesDir, name)
                context.assets.open("scripts/$name").use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
                out.setExecutable(true, false)
            }
        }
    }

    fun isEnabled(context: Context, id: String): Boolean =
        store(context).getBoolean(id, false)

    fun set(context: Context, tweak: Tweak, on: Boolean): Boolean {
        val ok = when (tweak.id) {
            "custom_systemux" -> SystemUx.set(context, on)
            "custom_homes" -> CustomHome.set(context, on)
            else -> runRoot(if (on) tweak.onCmd else tweak.offCmd)
        }
        if (ok) store(context).edit().putBoolean(tweak.id, on).apply()
        return ok
    }

    fun runAction(tweak: Tweak): Boolean = runRoot(tweak.actionCmd)

    /** Re-applies every enabled tweak after root comes back. */
    fun applyEnabled(context: Context) {
        Thread {
            runCatching {
                ensureScripts(context)
                for (tweak in TWEAKS) {
                    if (!isEnabled(context, tweak.id)) continue
                    when (tweak.id) {
                        "custom_systemux" -> SystemUx.set(context, true)
                        "custom_homes" -> CustomHome.set(context, true)
                        else -> if (tweak.onCmd.isNotEmpty()) runRoot(tweak.onCmd)
                    }
                }
            }
        }.start()
    }

    fun runRoot(command: String): Boolean = runRootResult(command).first

    fun runRootResult(command: String): Pair<Boolean, String> = try {
        RootShell.exec(command, 30)
    } catch (_: Throwable) {
        false to ""
    }

    fun output(command: String): String {
        val (ok, out) = runRootResult(command)
        return if (ok) out else ""
    }

    fun contextOrNull(): Context? = runCatching { VoxelApp.appContext }.getOrNull()
}

// Made by dup3r
