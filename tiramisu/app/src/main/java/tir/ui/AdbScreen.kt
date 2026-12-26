package tir.am.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tir.am.TiramisuSettings
import tir.am.root.AdbBin
import tir.am.root.AdbWifi
import tir.am.root.Runner




@Composable
fun AdbScreen(settings: TiramisuSettings) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tiramisu_settings", 0) }

    var rooted by remember { mutableStateOf(Runner.instance.rooted) }
    var paired by remember { mutableStateOf(prefs.getBoolean("paired", false)) }
    var serial by remember { mutableStateOf<String?>(null) }
    var endpoints by remember { mutableStateOf<List<AdbWifi.Endpoint>>(emptyList()) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val log = remember { androidx.compose.runtime.mutableStateListOf<String>() }

    fun addLog(s: String) {
        log.add(0, s)
        if (log.size > 8) log.removeAt(log.size - 1)
    }

    val discovery = remember { AdbWifi.Discovery(context) }

    fun refreshSerial() {
        Thread {
            val d = AdbBin.devices(context)
            val s = AdbBin.firstSerial(d.out)
            serial = s
            rooted = Runner.instance.suAlive()
        }.start()
    }

    LaunchedEffect(Unit) {
        discovery.addListener { upd -> endpoints = upd.endpoints }
        discovery.start()
        refreshSerial()
    }

    val pairEp = endpoints.firstOrNull { it.pairing }
    val connectEp = endpoints.firstOrNull { !it.pairing }

    fun pairAndConnect() {
        val ep = endpoints.firstOrNull { it.pairing }
        if (ep == null) {
            note = "nothing yet, open the pairing dialog on the headset"
            return
        }
        if (code.trim().length != 6) {
            note = "type the 6 digit code shown on the headset"
            return
        }
        busy = true
        note = null
        Thread {
            try {
                addLog("pairing to ${ep.host}:${ep.port} ...")
                val r = AdbBin.pair(context, "${ep.host}:${ep.port}", code.trim())
                addLog(r.out.trim())
                if (!r.out.contains("Successfully paired")) {
                    note = "pairing did not take, open the dialog again and retry"
                    return@Thread
                }
                prefs.edit().putBoolean("paired", true).apply()
                paired = true
                addLog("paired - restarting local adb server")
                AdbBin.killServer(context)
                AdbBin.startServer(context)
                
                val target = endpoints.firstOrNull { !it.pairing }?.let { "${it.host}:${it.port}" }
                    ?: "localhost:5555"
                addLog("connecting $target ...")
                val c = AdbBin.connect(context, target)
                addLog(c.out.trim().ifEmpty { "(no output)" })
                refreshSerial()
                note = if (serial != null) "connected" else "paired, waiting for connect"
            } catch (e: Exception) {
                note = e.message ?: "pairing crashed"
            } finally {
                busy = false
            }
        }.start()
    }

    fun connectOnly() {
        busy = true
        note = null
        Thread {
            try {
                val targets = mutableListOf("localhost:5555")
                endpoints.firstOrNull { !it.pairing }?.let { targets.add(0, "${it.host}:${it.port}") }
                for (target in targets) {
                    addLog("connecting $target ...")
                    val c = AdbBin.connect(context, target)
                    addLog(c.out.trim().ifEmpty { "(no output)" })
                    refreshSerial()
                    if (serial != null) break
                }
                note = if (serial != null) "connected" else "could not connect, check wireless debugging on the headset"
            } catch (e: Exception) {
                note = e.message ?: "connect crashed"
            } finally {
                busy = false
            }
        }.start()
    }

    LaunchedEffect(paired) {
        while (true) {
            kotlinx.coroutines.delay(5000)
            if (serial == null && paired && !busy) connectOnly()
        }
    }

    
    
    fun openDevSettings() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        val attempts = listOf(
            Intent().setClassName("com.android.settings",
                "com.android.settings.Settings\$WirelessDebuggingActivity").addFlags(flags),
            Intent().setClassName("com.android.settings",
                "com.android.settings.Settings\$DevelopmentSettingsDashboardActivity").addFlags(flags),
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(flags),
        )
        for (i in attempts) {
            try {
                context.startActivity(i)
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: Exception) {
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("ADB & Boot Root", style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, color = Color.White)

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    when {
                        serial != null -> "headset connected"
                        paired -> "paired, waiting for the headset to come online"
                        else -> "not paired yet"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    if (AdbBin.present(context)) "adb is bundled and ready to pair"
                        else "adb is missing from this install, reinstall the app",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Color.White,
                )
            }
        }

        if (!paired) {
            Text("Pair with the headset", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                when {
                    pairEp != null -> "headset found, type the code below"
                    connectEp != null -> "headset reachable, no pairing needed"
                    else -> "searching for the headset, open Pair device on it"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("code") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                Button(onClick = { pairAndConnect() }, enabled = !busy) {
                    Text(if (busy) "pairing..." else "Pair")
                }
            }
            if (connectEp != null) {
                OutlinedButton(onClick = { connectOnly() }, enabled = !busy) {
                    Text("Connect without pairing")
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { connectOnly() }, enabled = !busy && serial == null) {
                    Text(if (serial != null) "Connected" else "Connect")
                }
                OutlinedButton(onClick = {
                    prefs.edit().putBoolean("paired", false).apply()
                    paired = false
                    code = ""
                }) {
                    Text("Reset pairing")
                }
            }
        }

        note?.let {
            Text(it, color = if (it.startsWith("pairing failed") || it.contains("failed"))
                WarnAmber else OkGreen, style = MaterialTheme.typography.bodyMedium)
        }

        if (log.isNotEmpty()) {
            Text(
                log.take(8).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color.White,
            )
        }

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { openDevSettings() }) {
                Text("Open dev settings", color = Color.White)
            }
        }
    }
}
