package com.voxel.root.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.Headset
import com.voxel.root.core.LogStore
import com.voxel.root.core.Prefs
import com.voxel.root.core.Updater

@Composable
fun SettingsScreen(prefs: Prefs, onPrefs: (Prefs) -> Unit) {
    val context = LocalContext.current
    val update = Updater.status
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(bottom = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        VoxelPanel(Modifier.fillMaxWidth(), accent = Lime) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "BEHAVIOR",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = Lime,
                    fontWeight = FontWeight.Bold,
                )
                SettingRow("Root on boot", "Runs the engine once on every boot, with crash protection") {
                    Switch(
                        checked = prefs.rootOnBoot,
                        onCheckedChange = { on ->
                            onPrefs(prefs.copy(rootOnBoot = on, crashStalls = 0))
                        },
                        colors = voxelSwitch(),
                    )
                }
                SettingRow("Auto-open SukiSU Nova", "Opens the manager right after root is verified") {
                    Switch(
                        checked = prefs.autoOpenManager,
                        onCheckedChange = { on -> onPrefs(prefs.copy(autoOpenManager = on)) },
                        colors = voxelSwitch(),
                    )
                }
                SettingRow("Keep screen on while rooting", "Stops the display from sleeping during a run") {
                    Switch(
                        checked = prefs.keepScreenOn,
                        onCheckedChange = { on -> onPrefs(prefs.copy(keepScreenOn = on)) },
                        colors = voxelSwitch(),
                    )
                }
                SettingRow("Auto-update from GitHub", "Checks GitHub releases on launch and installs a newer APK") {
                    Switch(
                        checked = prefs.autoUpdate,
                        onCheckedChange = { on -> onPrefs(prefs.copy(autoUpdate = on)) },
                        colors = voxelSwitch(),
                    )
                }
            }
        }
        VoxelPanel(Modifier.fillMaxWidth(), accent = Lime) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "UPDATES",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = Lime,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Installed: v${Updater.currentVersion(context)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextPrimary,
                )
                Text(
                    update.error?.let { "Update failed: $it" } ?: update.message,
                    fontSize = 12.sp,
                    color = if (update.error != null) Coral else TextSecondary,
                )
                if (update.progress >= 0 && update.busy) {
                    Text(
                        "Progress: ${update.progress}%",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Teal,
                    )
                }
                SmallButton(
                    label = if (update.busy) "Working…" else "Check for updates",
                    enabled = !update.busy,
                ) {
                    val app = context.applicationContext
                    Thread { runCatching { Updater.checkAndUpdate(app, auto = false) } }.start()
                }
            }
        }
        VoxelPanel(Modifier.fillMaxWidth(), accent = Teal) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "DEVICE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = Teal,
                    fontWeight = FontWeight.Bold,
                )
                InfoRow("Headset", "${Headset.detect()?.label ?: "Unknown"} (${Build.DEVICE})")
                InfoRow("Model", Build.MODEL)
                InfoRow("Android", Build.VERSION.RELEASE)
                InfoRow("Kernel", System.getProperty("os.version") ?: "unknown")
            }
        }
        VoxelPanel(Modifier.fillMaxWidth(), accent = Teal) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "LOGS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = Teal,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Engine, console, ADB and script logs save automatically to a file on the headset.",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
                InfoRow("File", LogStore.file(context).absolutePath)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Save log file") {
                        val saved = runCatching { LogStore.export(context) }.getOrNull()
                        val msg = if (saved != null) "Saved to ${saved.absolutePath}" else "Save failed"
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                    SmallButton("Share log file") {
                        val shared = LogStore.share(context)
                        if (!shared) {
                            Toast.makeText(
                                context,
                                "No share app found - log copied to clipboard instead",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                    SmallButton("Send logs to GitHub") {
                        val opened = LogStore.sendToGitHub(context)
                        Toast.makeText(
                            context,
                            if (opened) "Opened a GitHub issue with your log - press Submit to send"
                            else "Log copied to clipboard - open github.com/dup3r-panther/voxel-root/issues",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
        VoxelPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "ABOUT",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                )
                Text("Voxel Root 2.1.4", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    "Voxel Root roots the headset at runtime. It does not write to the system partition, " +
                        "and a reboot clears root. Enabled tweaks are applied again after each root. " +
                        "The app package is com.voxel.root.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, desc: String, trailing: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(desc, fontSize = 11.sp, color = TextSecondary)
        }
        trailing()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.width(74.dp))
        Text(
            value,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

// Made by dup3r
