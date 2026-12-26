package com.voxel.root.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.AdbBinary
import com.voxel.root.core.AdbDiscovery
import com.voxel.root.core.LogStore
import com.voxel.root.core.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdbScreen(prefs: Prefs, onPrefs: (Prefs) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val discovery = remember { AdbDiscovery(context) }
    val endpoints = discovery.endpoints
    var serial by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var log by remember { mutableStateOf(listOf<String>()) }

    fun addLog(text: String) {
        log = (listOf(text) + log).take(10)
        LogStore.append("ADB", text)
    }

    suspend fun refreshSerial() {
        serial = withContext(Dispatchers.IO) {
            AdbBinary.firstSerial(AdbBinary.devices(context).out)
        }
    }

    suspend fun connectOnly() {
        busy = true
        note = null
        try {
            val targets = mutableListOf("localhost:5555")
            endpoints.firstOrNull { !it.pairing }?.let { targets.add(0, "${it.host}:${it.port}") }
            for (target in targets) {
                addLog("connecting $target …")
                val out = withContext(Dispatchers.IO) { AdbBinary.connect(context, target) }.out.trim()
                addLog(out.ifEmpty { "(no output)" })
                refreshSerial()
                if (serial != null) break
            }
            note = if (serial != null) "Connected" else "Could not connect - check Wireless debugging on the headset"
        } finally {
            busy = false
        }
    }

    suspend fun pairAndConnect() {
        val endpoint = endpoints.firstOrNull { it.pairing }
        if (endpoint == null) {
            note = "No pairing service yet. Open the pairing dialog on the headset."
            return
        }
        if (code.trim().length != 6) {
            note = "Type the 6 digit code shown on the headset"
            return
        }
        busy = true
        note = null
        try {
            addLog("pairing to $endpoint …")
            val result = withContext(Dispatchers.IO) {
                AdbBinary.pair(context, endpoint.toString(), code.trim())
            }
            addLog(result.out.trim())
            if (!result.out.contains("Successfully paired")) {
                note = "Pairing did not take. Open the dialog again and retry."
                return
            }
            onPrefs(prefs.copy(adbPaired = true))
            addLog("paired - restarting local adb server")
            withContext(Dispatchers.IO) {
                AdbBinary.killServer(context)
                AdbBinary.startServer(context)
            }
            connectOnly()
            note = if (serial != null) "Connected" else "Paired, waiting for connect"
        } finally {
            busy = false
        }
    }

    fun openDevSettings() {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        val attempts = listOf(
            Intent().setClassName(
                "com.android.settings",
                "com.android.settings.Settings\$WirelessDebuggingActivity",
            ).addFlags(flags),
            Intent().setClassName(
                "com.android.settings",
                "com.android.settings.Settings\$DevelopmentSettingsDashboardActivity",
            ).addFlags(flags),
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(flags),
        )
        for (intent in attempts) {
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(Unit) {
        discovery.start()
        onDispose { discovery.stop() }
    }
    LaunchedEffect(Unit) { refreshSerial() }
    LaunchedEffect(prefs.adbPaired, serial) {
        while (prefs.adbPaired) {
            delay(5000)
            if (serial == null && !busy) connectOnly()
        }
    }

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VoxelPanel(Modifier.fillMaxWidth(), accent = if (serial != null) Lime else Line) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        when {
                            serial != null -> "Headset connected"
                            prefs.adbPaired -> "Paired - waiting for the headset"
                            else -> "Not paired yet"
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Text(
                        serial ?: "no adb device",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = if (serial != null) Teal else TextSecondary,
                    )
                    Text(
                        if (AdbBinary.present(context)) "adb is bundled and ready"
                        else "adb is missing from this install - reinstall the app",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = TextSecondary,
                    )
                }
            }

            if (!prefs.adbPaired) {
                VoxelPanel(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Text(
                            "Pair with the headset",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                        )
                        val pairing = endpoints.firstOrNull { it.pairing }
                        val connectable = endpoints.firstOrNull { !it.pairing }
                        Text(
                            when {
                                pairing != null -> "Pairing service found at $pairing"
                                connectable != null -> "Headset reachable at $connectable - no pairing needed"
                                else -> "Searching… open Pair device in Wireless debugging"
                            },
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextSecondary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = code,
                                onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("Pairing code") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { scope.launch { pairAndConnect() } },
                                enabled = !busy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = OnLime),
                            ) {
                                Text(if (busy) "Pairing…" else "Pair", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (connectable != null) {
                            SmallButton("Connect without pairing") { scope.launch { connectOnly() } }
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { scope.launch { connectOnly() } },
                        enabled = !busy && serial == null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = OnLime),
                    ) {
                        Text(if (serial != null) "Connected" else "Connect", fontWeight = FontWeight.SemiBold)
                    }
                    SmallButton("Reset pairing") {
                        onPrefs(prefs.copy(adbPaired = false))
                        code = ""
                    }
                }
            }

            note?.let { message ->
                val failed = message.contains("not", true) ||
                    message.contains("Could not") ||
                    message.contains("did not")
                Text(message, fontSize = 12.sp, color = if (failed) Amber else Lime)
            }
            SmallButton("Open developer settings") { openDevSettings() }
        }

        VoxelPanel(Modifier.weight(1f).fillMaxHeight(), accent = Teal) {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "PAIRING LOG",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = Teal,
                    fontWeight = FontWeight.Bold,
                )
                if (log.isEmpty()) {
                    Text("Actions appear here", fontSize = 11.sp, color = TextSecondary)
                } else {
                    Column(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        for (line in log) {
                            Text(
                                line,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextSecondary,
                            )
                        }
                    }
                }
                if (endpoints.isNotEmpty()) {
                    Text(
                        "FOUND SERVICES",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        color = Teal,
                        fontWeight = FontWeight.Bold,
                    )
                    for (endpoint in endpoints) {
                        Text(
                            "${endpoint} · ${if (endpoint.pairing) "pairing" else "connect"}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = TextPrimary,
                        )
                    }
                }
            }
        }
    }
}

// Made by dup3r
