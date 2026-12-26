package com.voxel.root.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.voxel.root.core.AdbBinary
import com.voxel.root.core.EnginePhase
import com.voxel.root.core.Prefs
import com.voxel.root.core.RootEngine
import com.voxel.root.core.ScriptInjector
import com.voxel.root.core.ScriptStore
import com.voxel.root.core.TweakEngine
import com.voxel.root.core.Updater
import kotlinx.coroutines.delay

class VoxelRootActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        RootEngine.shared.libDir = applicationInfo.nativeLibraryDir
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_SECURE_SETTINGS,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                Settings.Global.putInt(contentResolver, "adb_wifi_enabled", 1)
            }
        }
        setContent {
            VoxelTheme { VoxelShell() }
        }
    }
}

enum class Tab(val label: String, val blurb: String, val icon: ImageVector) {
    HOME("Dashboard", "Root status and engine output", Icons.Rounded.Home),
    TWEAKS("Tweaks", "System, home, input and network", Icons.Rounded.Tune),
    SCRIPTS("Scripts", "Frida injection manager", Icons.Rounded.Code),
    ADB("ADB", "Wireless debugging and pairing", Icons.Rounded.Wifi),
    CONSOLE("Console", "Root shell over adb", Icons.Rounded.Terminal),
    SETTINGS("Settings", "Behavior and about", Icons.Rounded.Settings),
}

@Composable
private fun VoxelShell() {
    val context = LocalContext.current
    var intro by remember { mutableStateOf(true) }
    if (intro) {
        SplashScreen { intro = false }
        return
    }

    val engine = RootEngine.shared
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var prefs by remember { mutableStateOf(Prefs.load(context)) }
    fun updatePrefs(next: Prefs) {
        prefs = next
        next.save(context)
    }

    LaunchedEffect(Unit) {
        TweakEngine.ensureScripts(context)
        ScriptStore.load(context)
        ScriptInjector.start(context)
        engine.loadSaved(context)
        Thread { engine.recoverLastRun(context.applicationContext) }.start()
        engine.checkLive(context)
        if (prefs.autoUpdate) {
            val app = context.applicationContext
            Thread { runCatching { Updater.checkAndUpdate(app, auto = true) } }.start()
        }
        var probes = 0
        while (!engine.rooted && probes < 80) {
            delay(3000)
            engine.checkLive(context)
            probes++
            if (probes == 4 && prefs.rootOnBoot &&
                engine.phase == EnginePhase.IDLE && engine.error == null
            ) {
                engine.start(context)
            }
        }
    }

    LaunchedEffect(engine.phase) {
        if (engine.phase == EnginePhase.READY && prefs.autoOpenManager) openManager(context)
    }

    Box(Modifier.fillMaxSize()) {
        VoxelBackdrop(Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize()) {
            SideRail(tab, onSelect = { tab = it })
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Header(
                    tab = tab,
                    engine = engine,
                    onManager = { openManager(context) },
                    onRefresh = { engine.checkLive(context) },
                )
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        (fadeIn(tween(240)) +
                            slideInHorizontally(tween(300)) { if (forward) it / 8 else -it / 8 }) togetherWith
                            (fadeOut(tween(140)) +
                                slideOutHorizontally(tween(200)) { if (forward) -it / 10 else it / 10 })
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = "tab",
                ) { current ->
                    when (current) {
                        Tab.HOME -> HomeScreen(prefs, { updatePrefs(it) }, { openManager(context) })
                        Tab.TWEAKS -> TweaksScreen()
                        Tab.SCRIPTS -> ScriptsScreen()
                        Tab.ADB -> AdbScreen(prefs, { updatePrefs(it) })
                        Tab.CONSOLE -> ConsoleScreen()
                        Tab.SETTINGS -> SettingsScreen(prefs, { updatePrefs(it) })
                    }
                }
            }
        }
        Text(
            "Made by dup3r",
            fontSize = 9.sp,
            color = TextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun SideRail(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(
        modifier = Modifier.fillMaxHeight().width(98.dp).padding(top = 14.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        VoxelMark(Modifier.size(40.dp), animate = true)
        Spacer(Modifier.height(8.dp))
        Tab.entries.forEach { item ->
            val active = item == selected
            val bg by animateColorAsState(
                if (active) Lime.copy(alpha = 0.13f) else Color.Transparent,
                label = "navBg",
            )
            val tint by animateColorAsState(if (active) Lime else TextSecondary, label = "navTint")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .tap { onSelect(item) }
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    item.icon,
                    contentDescription = item.label,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    item.label,
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) TextPrimary else TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun Header(
    tab: Tab,
    engine: RootEngine,
    onManager: () -> Unit,
    onRefresh: () -> Unit,
) {
    val status = when {
        engine.rooted -> "ROOTED"
        engine.phase == EnginePhase.RUNNING -> "ROOTING"
        engine.phase == EnginePhase.FAILED -> "FAILED"
        else -> "STANDBY"
    }
    val color = when (status) {
        "ROOTED" -> Lime
        "ROOTING" -> Amber
        "FAILED" -> Coral
        else -> TextSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tab.label, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(tab.blurb, fontSize = 12.sp, color = TextSecondary)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Panel.copy(alpha = 0.9f))
                .tap { onRefresh() }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Dot(color, 8, pulse = status != "STANDBY")
            Text(
                status,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = color,
            )
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = "Refresh status",
                tint = TextSecondary,
                modifier = Modifier.size(13.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (engine.rooted) Lime else PanelHigh)
                .tap(enabled = engine.rooted) { onManager() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                Icons.Rounded.Security,
                contentDescription = null,
                tint = if (engine.rooted) OnLime else TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(15.dp),
            )
            Text(
                "Manager",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (engine.rooted) OnLime else TextSecondary.copy(alpha = 0.5f),
            )
        }
    }
}

private fun openManager(context: Context) {
    val launch = runCatching {
        context.packageManager.getLaunchIntentForPackage("com.sukisu.nova")
    }.getOrNull()
    if (launch != null) {
        runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    runCatching {
        val serial = AdbBinary.firstSerial(AdbBinary.devices(context).out)
        if (serial != null) {
            AdbBinary.shell(
                context, serial,
                "monkey -p com.sukisu.nova -c android.intent.category.LAUNCHER 1",
                timeoutSec = 20,
            )
        }
    }
}

// Made by dup3r
