package tir.am.ui

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tir.am.scripts.ScriptEntry
import tir.am.scripts.ScriptEngine
import tir.am.scripts.Scripts
import tir.am.scripts.TARGET_ALL_GAMES

private data class AppRow(val pkg: String, val label: String, val icon: Drawable?)

@Composable
fun ScriptsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        Scripts.load(context)
        ScriptEngine.start(context)
    }

    var editTarget by remember { mutableStateOf<ScriptEntry?>(null) }
    var categoryDialog by remember { mutableStateOf(false) }
    var renameCategory by remember { mutableStateOf<tir.am.scripts.ScriptCategory?>(null) }
    var confirmDelete by remember { mutableStateOf<ScriptEntry?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes == null) {
            importError = "could not read that file"
            return@rememberLauncherForActivityResult
        }
        if (bytes.size > 8 * 1024 * 1024) {
            importError = "script is too large (8 MB cap)"
            return@rememberLauncherForActivityResult
        }
        val name = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.removeSuffix(".js")
            ?.takeIf { it.isNotBlank() }
            ?: "imported script"
        val entry = Scripts.import(context, name, bytes)
        editTarget = entry
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InjectorStatusTile(
            onAddScript = { importLauncher.launch(arrayOf("*/*")) },
            onNewCategory = { categoryDialog = true },
        )

        val categories = Scripts.categories.toList()
        val uncategorized = Scripts.entries.filter { it.category == null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            for (cat in categories) {
                item(key = "cat-${cat.id}") {
                    CategoryHeader(
                        category = cat,
                        onToggle = { on -> Scripts.setCategoryEnabled(context, cat.id, on) },
                        onEdit = { renameCategory = cat },
                    )
                }
                val inCat = Scripts.entries.filter { it.category == cat.id }
                for (entry in inCat) {
                    item(key = "script-${entry.id}") {
                        ScriptRow(
                            entry = entry,
                            dimmed = !cat.enabled,
                            onClick = { editTarget = entry },
                            onToggle = { on -> Scripts.setScriptEnabled(context, entry.id, on) },
                        )
                    }
                }
            }
            if (uncategorized.isNotEmpty()) {
                item(key = "cat-none") {
                    Text(
                        text = "Uncategorized",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }
                for (entry in uncategorized) {
                    item(key = "script-${entry.id}") {
                        ScriptRow(
                            entry = entry,
                            dimmed = false,
                            onClick = { editTarget = entry },
                            onToggle = { on -> Scripts.setScriptEnabled(context, entry.id, on) },
                        )
                    }
                }
            }
            if (Scripts.entries.isEmpty()) {
                item(key = "empty") {
                    BentoTile(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        ) {
                            Text(
                                text = "No scripts yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Pick a .js file, choose the game it belongs to " +
                                    "(or All games), and it gets injected automatically " +
                                    "whenever that game runs - until you toggle it off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    editTarget?.let { entry ->
        ScriptEditDialog(
            entry = entry,
            onDismiss = { editTarget = null },
            onSave = {
                Scripts.update(context, it)
                editTarget = null
            },
            onDelete = {
                confirmDelete = entry
            },
        )
    }

    if (categoryDialog) {
        TextDialog(
            title = "New category",
            placeholder = "Category name",
            initial = "",
            confirmLabel = "Create",
            onDismiss = { categoryDialog = false },
            onConfirm = { name ->
                if (name.isNotBlank()) Scripts.addCategory(context, name.trim())
                categoryDialog = false
            },
        )
    }

    renameCategory?.let { cat ->
        TextDialog(
            title = "Edit category",
            placeholder = "Category name",
            initial = cat.name,
            confirmLabel = "Save",
            showDelete = true,
            onDismiss = { renameCategory = null },
            onConfirm = { name ->
                if (name.isNotBlank()) Scripts.renameCategory(context, cat.id, name.trim())
                renameCategory = null
            },
            onDelete = {
                Scripts.deleteCategory(context, cat.id)
                renameCategory = null
            },
        )
    }

    confirmDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete script") },
            text = { Text("\"${entry.name}\" and its .js file will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    Scripts.delete(context, entry)
                    confirmDelete = null
                    editTarget = null
                }) { Text("Delete", color = ErrRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
        )
    }

    importError?.let { msg ->
        AlertDialog(
            onDismissRequest = { importError = null },
            title = { Text("Import failed") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { importError = null }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun InjectorStatusTile(
    onAddScript: () -> Unit,
    onNewCategory: () -> Unit,
) {
    BentoTile(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(
                    color = when {
                        ScriptEngine.running.value && ScriptEngine.liveCount.value > 0 -> OkGreen
                        ScriptEngine.running.value -> InfoBlue
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Frida scripts",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val live = ScriptEngine.liveCount.value
                    Text(
                        text = when {
                            !ScriptEngine.running.value -> "injector idle"
                            live > 0 -> "injecting into $live session${if (live == 1) "" else "s"}"
                            else -> "watching for targets"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAddScript,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.heightIn(min = 38.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add script", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onNewCategory,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.heightIn(min = 38.dp),
                ) {
                    Icon(
                        Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("New category", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CategoryHeader(
    category: tir.am.scripts.ScriptCategory,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        ) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = "Edit category",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
            Switch(checked = category.enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun ScriptRow(
    entry: ScriptEntry,
    dimmed: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val armed = Scripts.categoryEnabled(entry.category)
    BentoTile(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
                .alpha(if (dimmed && !entry.enabled) 0.45f else 1f),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        entry.targetAll -> "All games"
                        else -> entry.target
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.targetAll) WarnAmber
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.category != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = Scripts.categoryName(entry.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Switch(
                checked = entry.enabled,
                enabled = armed,
                onCheckedChange = onToggle,
            )
        }
    }
}

@Composable
private fun ScriptEditDialog(
    entry: ScriptEntry,
    onDismiss: () -> Unit,
    onSave: (ScriptEntry) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember(entry.id) { mutableStateOf(entry.name) }
    var target by remember(entry.id) { mutableStateOf(entry.target) }
    var category by remember(entry.id) { mutableStateOf(entry.category) }
    var enabled by remember(entry.id) { mutableStateOf(entry.enabled) }
    var picking by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Script") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Target",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = if (target == TARGET_ALL_GAMES) "All games" else target,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { picking = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) { Text("Choose") }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CategoryChip(
                        label = "None",
                        selected = category == null,
                        onClick = { category = null },
                    )
                    for (cat in Scripts.categories) {
                        CategoryChip(
                            label = cat.name,
                            selected = category == cat.id,
                            onClick = { category = cat.id },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enabled", modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        entry.copy(
                            name = name.ifBlank { entry.name },
                            target = target,
                            category = category,
                            enabled = enabled,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ErrRed)
            }
        },
    )

    if (picking) {
        AppPickerDialog(
            current = target,
            onPick = { pkg ->
                target = pkg
                picking = false
            },
            onDismiss = { picking = false },
            context = context,
        )
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (selected) null else BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun AppPickerDialog(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    context: Context,
) {
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppRow>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            loadApps(context)
        }
    }

    val filtered = if (query.isBlank()) apps else apps.filter {
        it.label.contains(query, ignoreCase = true) ||
            it.pkg.contains(query, ignoreCase = true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick a game") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter apps…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onPick(TARGET_ALL_GAMES)
                        },
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = "All games",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "injects into whatever game is in the foreground",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filtered, key = { it.pkg }) { app ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(app.pkg) }
                                .padding(horizontal = 4.dp, vertical = 7.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = app.pkg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (app.pkg == current) {
                                Text(
                                    text = "current",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OkGreen,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun TextDialog(
    title: String,
    placeholder: String,
    initial: String,
    confirmLabel: String,
    showDelete: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) { Text(confirmLabel) }
        },
        dismissButton = {
            Row {
                if (showDelete && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = ErrRed)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun loadApps(context: Context): List<AppRow> {
    val pm = context.packageManager
    val self = context.packageName
    return runCatching {
        pm.getInstalledPackages(0).mapNotNull { info ->
            val pkg = info.packageName
            if (pkg == self) return@mapNotNull null
            val app = info.applicationInfo ?: return@mapNotNull null
            AppRow(
                pkg = pkg,
                label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(pkg),
                icon = null,
            )
        }.sortedWith(compareBy({ it.label.lowercase() }))
    }.getOrDefault(emptyList())
}
