package com.voxel.root.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.ALL_GAMES
import com.voxel.root.core.FridaScript
import com.voxel.root.core.ScriptInjector
import com.voxel.root.core.ScriptStore

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}.getOrNull()

@Composable
fun ScriptsScreen() {
    val context = LocalContext.current
    val scripts = ScriptStore.scripts
    var editing by remember { mutableStateOf<FridaScript?>(null) }
    var creating by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            note = "Could not read that file"
            return@rememberLauncherForActivityResult
        }
        val raw = displayName(context, uri) ?: "script"
        ScriptStore.import(context, raw.substringBeforeLast('.'), bytes, ALL_GAMES)
        note = "Imported $raw"
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Dot(if (ScriptInjector.running) Lime else TextSecondary, 8, pulse = ScriptInjector.running)
            Text(
                if (ScriptInjector.running) "Injector running · ${ScriptInjector.liveCount} live" else "Injector starting",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
            )
            SmallButton("New") { creating = true }
            SmallButton("Import file") { picker.launch(arrayOf("*/*")) }
        }
        note?.let { message ->
            Text(message, fontSize = 11.sp, color = Amber, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(8.dp))

        if (scripts.isEmpty()) {
            VoxelPanel(Modifier.fillMaxWidth(), accent = Teal) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("No scripts yet", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(
                        "Import a .js file or create one with New. A script injects when its toggle is on.",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(scripts, key = { it.id }) { script ->
                ScriptRow(
                    script = script,
                    onToggle = { on -> ScriptStore.setEnabled(context, script.id, on) },
                    onEdit = { editing = script },
                    onDelete = {
                        ScriptStore.remove(context, script)
                        note = "Removed ${script.name}"
                    },
                )
            }
            item(key = "events") {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "INJECTOR LOG",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        color = Teal,
                        fontWeight = FontWeight.Bold,
                    )
                    if (ScriptInjector.events.isEmpty()) {
                        Text("No events yet", fontSize = 11.sp, color = TextSecondary)
                    } else {
                        for (entry in ScriptInjector.events.takeLast(8)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    entry.time,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = TextSecondary.copy(alpha = 0.7f),
                                )
                                Text(
                                    entry.text,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = logTagColor(entry.tag),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { script ->
        var pkg by remember(script.id) { mutableStateOf(if (script.allGames) "" else script.target) }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = PanelHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Target app", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "All games follows the foreground game. A package name targets one app only.",
                        fontSize = 12.sp,
                    )
                    SmallButton("All games") {
                        ScriptStore.update(context, script.copy(target = ALL_GAMES))
                        editing = null
                    }
                    OutlinedTextField(
                        value = pkg,
                        onValueChange = { pkg = it.trim() },
                        label = { Text("Package name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pkg.isNotEmpty()) ScriptStore.update(context, script.copy(target = pkg))
                    editing = null
                }) { Text("Use package", color = Lime) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false },
            containerColor = PanelHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("New Frida script", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("JavaScript") },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = body.isNotBlank(),
                    onClick = {
                        val label = name.ifBlank { "script" }
                        ScriptStore.import(context, name, body.toByteArray(), ALL_GAMES)
                        creating = false
                        note = "Added $label"
                    },
                ) { Text("Add", color = Lime) }
            },
            dismissButton = {
                TextButton(onClick = { creating = false }) { Text("Cancel", color = TextSecondary) }
            },
        )
    }
}

@Composable
private fun ScriptRow(
    script: FridaScript,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    VoxelPanel(accent = if (script.enabled) Lime else Line) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(script.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .clip(shape)
                        .background(PanelHigh)
                        .border(1.dp, Line, shape)
                        .tap { onEdit() }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (script.allGames) "All games" else script.target,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = Teal,
                    )
                }
            }
            Switch(checked = script.enabled, onCheckedChange = onToggle, colors = voxelSwitch())
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete script",
                    tint = Coral,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// Made by dup3r
