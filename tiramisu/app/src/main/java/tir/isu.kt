package tir.am

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tir.am.root.Runner
import tir.am.ui.AdbScreen
import tir.am.ui.Dest
import tir.am.ui.OkGreen
import tir.am.ui.RootScreen
import tir.am.ui.ScriptsScreen
import tir.am.ui.TerminalScreen
import tir.am.ui.SettingsScreen
import tir.am.ui.ShockwaveHost
import tir.am.ui.TiraCaramel
import tir.am.ui.TiramisuTheme
import tir.am.ui.TweaksScreen

class isu : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val runner = Runner.instance
        runner.libDir = applicationInfo.nativeLibraryDir
        Tweaks.appContext = applicationContext
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.WRITE_SECURE_SETTINGS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                android.provider.Settings.Global.putInt(
                    contentResolver, "adb_wifi_enabled", 1,
                )
            }
        }

        setContent {
            TiramisuTheme {
                var loading by remember { mutableStateOf(true) }
                if (loading) {
                    tir.am.ui.LoadingScreen { loading = false }
                    return@TiramisuTheme
                }
                val context = LocalContext.current
                var dest by rememberSaveable { mutableStateOf(Dest.ROOT) }




                LaunchedEffect(Unit) {
                    Thread {
                        runCatching {
                            val d = tir.am.root.AdbBin.devices(context)
                            val s = tir.am.root.AdbBin.firstSerial(d.out)
                            if (s == null) dest = Dest.ADB
                        }
                    }.start()
                }
                var quickJumpOpen by remember { mutableStateOf(false) }
                var settings by remember { mutableStateOf(TiramisuSettings.load(context)) }

                var tweakCategory by remember { mutableStateOf<tir.am.TweakCategory?>(null) }
                var tweakSub by remember { mutableStateOf<tir.am.TweakSub?>(null) }
                var settingsPage by remember { mutableStateOf<tir.am.ui.SettingsPage?>(null) }
                var settingsGroup by remember { mutableStateOf<tir.am.ui.SettingsGroup?>(null) }

                val drilled = when (dest) {
                    Dest.TWEAKS -> tweakCategory != null
                    Dest.SETTINGS -> settingsPage != null
                    Dest.TERMINAL -> true
                    else -> false
                }
                fun popDrill() {
                    when (dest) {
                        Dest.TWEAKS -> if (tweakSub != null) tweakSub = null
                        else if (tweakCategory != null) tweakCategory = null
                        Dest.SETTINGS -> if (settingsGroup != null) settingsGroup = null
                        else if (settingsPage != null) settingsPage = null
                        Dest.TERMINAL -> dest = Dest.ROOT
                        else -> {}
                    }
                }
                androidx.activity.compose.BackHandler(enabled = drilled) { popDrill() }

                fun changeSettings(s: TiramisuSettings) {
                    settings = s
                    s.save(context)
                }

                LaunchedEffect(Unit) {
                    Tweaks.ensureScripts(context)
                    tir.am.scripts.Scripts.load(context)
                    tir.am.scripts.ScriptEngine.start(context)
                    runner.launchRootCheck(context)
                    var tries = 0
                    while (!runner.rooted) {
                        kotlinx.coroutines.delay(3000)
                        runner.launchRootCheck(context)
                        tries++
                        if (tries == 4 && settings.rootOnBoot &&
                            runner.phase == Runner.Phase.IDLE && runner.error == null
                        ) {
                            runner.start(context)
                        }
                        if (tries > 60) break
                    }
                }


                LaunchedEffect(runner.phase) {
                    if (runner.phase == Runner.Phase.DONE && settings.autoOpenManager) {
                        openSukiSu(context)
                    }
                }

                ShockwaveHost(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Sidebar(
                        dest = dest,
                        onSelect = { dest = it },
                        onQuickJump = { quickJumpOpen = true },
                        onOpenManager = { openSukiSu(context) },
                        onOpenTerminal = { dest = Dest.TERMINAL },
                        rooted = runner.rooted,
                    )


                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        ContentHeader(
                            dest = dest,
                            runner = runner,
                            showBack = drilled,
                            onBack = { popDrill() },
                            onStatusTap = { dest = Dest.ROOT },
                            onQuickJump = { quickJumpOpen = true },
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            AnimatedContent(
                                targetState = dest,
                                transitionSpec = {
                                    val forward = targetState.ordinal > initialState.ordinal
                                    (
                                        if (forward) slideInHorizontally(tween(260)) { it / 4 }
                                        else slideInHorizontally(tween(260)) { -it / 4 }
                                    ) + fadeIn(tween(240)) togetherWith (
                                        if (forward) slideOutHorizontally(tween(200)) { -it / 4 }
                                        else slideOutHorizontally(tween(200)) { it / 4 }
                                    ) + fadeOut(tween(150))
                                },
                                label = "pane",
                            ) { d ->
                                when (d) {
                                    Dest.ROOT -> RootScreen(
                                        runner = runner,
                                        settings = settings,
                                        onSettingsChange = { changeSettings(it) },
                                        onOpenManager = { openSukiSu(context) },
                                    )
                                    Dest.SCRIPTS -> ScriptsScreen(
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Dest.TWEAKS -> TweaksScreen(
                                        category = tweakCategory,
                                        onCategoryChange = { tweakCategory = it },
                                        sub = tweakSub,
                                        onSubChange = { tweakSub = it },
                                    )
                                    Dest.TERMINAL -> TerminalScreen(
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Dest.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        onChange = { changeSettings(it) },
                                        page = settingsPage,
                                        onPageChange = { settingsPage = it },
                                        group = settingsGroup,
                                        onGroupChange = { settingsGroup = it },
                                    )
                                    Dest.ADB -> AdbScreen(settings = settings)
                                }
                            }
                        }
                    }
                }
                }

                if (quickJumpOpen) {
                    QuickJumpDialog(
                        onNavigate = { dest = it },
                        onOpenManager = { openSukiSu(context) },
                        onOpenTerminal = { dest = Dest.TERMINAL },
                        onDismiss = { quickJumpOpen = false },
                    )
                }
            }
        }
    }

    private fun openSukiSu(context: android.content.Context) {
        val intent = runCatching {
            context.packageManager.getLaunchIntentForPackage("com.sukisu.nova")
        }.getOrNull()
        if (intent != null) {
            runCatching {
                context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            }
        }
        
        
        runCatching {
            val serial = tir.am.root.AdbBin.firstSerial(
                tir.am.root.AdbBin.devices(context).out,
            )
            if (serial != null) {
                tir.am.root.AdbBin.shell(
                    context, serial,
                    "monkey -p com.sukisu.nova -c android.intent.category.LAUNCHER 1",
                    timeoutSec = 20,
                )
            }
        }
    }
}

@Composable
private fun Sidebar(
    dest: Dest,
    onSelect: (Dest) -> Unit,
    onQuickJump: () -> Unit,
    onOpenManager: () -> Unit,
    onOpenTerminal: () -> Unit,
    rooted: Boolean,
) {
    Column(
        modifier = Modifier
            .width(200.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(horizontal = 10.dp, vertical = 14.dp),
    ) {
        Text(
            text = "Tiramisu",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = TiraCaramel,
            modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
        )

        SidebarItem(
            label = "Root",
            icon = Icons.Rounded.Security,
            selected = dest == Dest.ROOT,
            onClick = { onSelect(Dest.ROOT) },
        )
        SidebarItem(
            label = "Scripts",
            icon = Icons.Rounded.Code,
            selected = dest == Dest.SCRIPTS,
            onClick = { onSelect(Dest.SCRIPTS) },
        )
        SidebarItem(
            label = "Tweaks",
            icon = Icons.Rounded.Tune,
            selected = dest == Dest.TWEAKS,
            onClick = { onSelect(Dest.TWEAKS) },
        )
        SidebarItem(
            label = "Settings",
            icon = Icons.Rounded.Settings,
            selected = dest == Dest.SETTINGS,
            onClick = { onSelect(Dest.SETTINGS) },
        )

        Spacer(Modifier.weight(1f))

        SidebarItem(
            label = "Manager",
            icon = Icons.Rounded.Security,
            selected = false,
            enabled = rooted,
            onClick = onOpenManager,
        )
        SidebarItem(
            label = "Terminal",
            icon = Icons.Rounded.Terminal,
            selected = false,
            enabled = rooted,
            onClick = onOpenTerminal,
        )
        IconButton(onClick = onQuickJump, modifier = Modifier.padding(start = 2.dp)) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = "Quick jump",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "Tiramisu 0.1.0",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 10.dp, top = 6.dp),
        )
    }
}

@Composable
private fun SidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> MaterialTheme.colorScheme.primaryContainer
                    else -> androidx.compose.ui.graphics.Color.Transparent
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun ContentHeader(
    dest: Dest,
    runner: Runner,
    showBack: Boolean,
    onBack: () -> Unit,
    onStatusTap: () -> Unit,
    onQuickJump: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TiraCaramel,
                )
            }
        }
        Text(
            text = dest.label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = TiraCaramel,
        )
        val statusLabel = when {
            runner.rooted -> "Rooted"
            runner.phase == Runner.Phase.RUNNING -> "Rooting"
            else -> null
        }
        if (statusLabel != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.clickable(onClick = onStatusTap),
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (runner.rooted) OkGreen
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onQuickJump) {
            Icon(Icons.Rounded.Search, contentDescription = "Quick jump")
        }
    }
}

@Composable
private fun QuickJumpDialog(
    onNavigate: (Dest) -> Unit,
    onOpenManager: () -> Unit,
    onOpenTerminal: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val items = remember {
        listOf(
            Triple("Root", "Runtime root flow", Icons.Rounded.Security) to 0,
            Triple("Scripts", "Frida script injection", Icons.Rounded.Code) to 1,
            Triple("Tweaks", "System, home, input & network tweaks", Icons.Rounded.Tune) to 2,
            Triple("Settings", "Boot guards & behavior", Icons.Rounded.Settings) to 3,
            Triple("SukiSU Nova", "Open the manager app", Icons.Rounded.Security) to 4,
            Triple("Terminal", "Open a root shell", Icons.Rounded.Terminal) to 5,
        )
    }
    val filtered = if (query.isBlank()) items else items.filter { (meta, _) ->
        meta.first.contains(query, ignoreCase = true) ||
            meta.second.contains(query, ignoreCase = true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick jump") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter screens & tools…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    filtered.forEach { (meta, action) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    when (action) {
                                        0 -> onNavigate(Dest.ROOT)
                                        1 -> onNavigate(Dest.SCRIPTS)
                                        2 -> onNavigate(Dest.TWEAKS)
                                        3 -> onNavigate(Dest.SETTINGS)
                                        4 -> onOpenManager()
                                        5 -> onOpenTerminal()
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                meta.third,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    meta.first,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    meta.second,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
