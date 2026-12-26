package com.voxel.root.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.EnginePhase
import com.voxel.root.core.Headset
import com.voxel.root.core.LogStore
import com.voxel.root.core.Prefs
import com.voxel.root.core.RootEngine
import com.voxel.root.core.TweakEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(prefs: Prefs, onPrefs: (Prefs) -> Unit, onOpenManager: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val engine = RootEngine.shared
    val phase = engine.phase
    val busy = phase == EnginePhase.RUNNING
    val ready = phase == EnginePhase.READY && engine.rooted
    val failed = phase == EnginePhase.FAILED

    DisposableEffect(busy, prefs.keepScreenOn) {
        view.keepScreenOn = prefs.keepScreenOn && busy
        onDispose { view.keepScreenOn = false }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Appear(0, Modifier.fillMaxWidth().weight(4f)) {
            RootHero(
                engine = engine,
                busy = busy,
                ready = ready,
                failed = failed,
                onOpenManager = onOpenManager,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().weight(5f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Appear(1, Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BootCard(prefs, onPrefs, Modifier.fillMaxWidth().weight(1f))
                    HelperCard(Modifier.fillMaxWidth().weight(1f))
                }
            }
            Appear(2, Modifier.weight(1.5f).fillMaxHeight()) {
                LogCard(engine, Modifier.fillMaxSize())
            }
        }
    }

    engine.replayPrompt?.let { bootId ->
        AlertDialog(
            onDismissRequest = { engine.replayPrompt = null },
            containerColor = PanelHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Reboot recommended", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This boot already ran the exploit (boot ${bootId.take(8)}).\n\n" +
                        "Running it again on the same boot can crash or restart VR. Reboot the headset, " +
                        "turn Wireless debugging back on, then tap Root.\n\n" +
                        "You can still force a retry at your own risk.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    engine.replayPrompt = null
                    engine.start(context, force = true)
                }) { Text("RUN ANYWAY", color = Lime) }
            },
            dismissButton = {
                TextButton(onClick = { engine.replayPrompt = null }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun RootHero(
    engine: RootEngine,
    busy: Boolean,
    ready: Boolean,
    failed: Boolean,
    onOpenManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accent by animateColorAsState(
        targetValue = when {
            ready -> Lime
            failed -> Coral
            busy -> Teal
            else -> Lime.copy(alpha = 0.8f)
        },
        animationSpec = tween(450),
        label = "heroAccent",
    )
    val headline = when {
        ready -> "Root is live"
        failed -> "Root failed"
        busy -> "Working…"
        else -> "Not rooted"
    }
    val blurb = when {
        ready -> "Root stays until the next reboot"
        failed -> engine.error ?: "Something went wrong - try again"
        busy -> engine.headline.ifBlank { "Running the engine - this takes a moment" }
        else -> "Tap the button to start the root flow"
    }
    VoxelPanel(modifier = modifier, accent = accent) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            RingButton(
                active = busy || ready,
                accent = accent,
                onClick = { if (!busy && !ready) engine.start(context) },
            ) {
                when {
                    ready -> Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Rooted",
                        tint = Lime,
                        modifier = Modifier.size(40.dp),
                    )
                    failed -> Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = "Root failed",
                        tint = Coral,
                        modifier = Modifier.size(40.dp),
                    )
                    busy -> CircularProgressIndicator(
                        modifier = Modifier.size(40.dp),
                        strokeWidth = 3.dp,
                        color = Teal,
                        trackColor = Line,
                    )
                    else -> Icon(
                        Icons.Rounded.PowerSettingsNew,
                        contentDescription = "Root",
                        tint = Lime,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = deviceLine(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = Teal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedContent(
                    targetState = headline,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically(tween(280)) { it / 3 }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 3 })
                    },
                    label = "headline",
                ) { text ->
                    Text(
                        text,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (failed) Coral else TextPrimary,
                    )
                }
                AnimatedContent(
                    targetState = blurb,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                    label = "blurb",
                ) { text ->
                    Text(
                        text,
                        fontSize = 12.sp,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("KERNEL ${kernelFamily()}")
                    Chip("MODE RUNTIME")
                    Chip("RESET REBOOT")
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    ready -> {
                        Button(
                            onClick = onOpenManager,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = OnLime),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            modifier = Modifier.height(40.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("SukiSU Nova", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { engine.start(context) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Line),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, "Run again", Modifier.size(14.dp), tint = TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Run again", fontSize = 12.sp, color = TextPrimary)
                        }
                    }
                    failed -> Button(
                        onClick = {
                            engine.reset()
                            engine.start(context)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = OnLime),
                        contentPadding = PaddingValues(horizontal = 26.dp),
                        modifier = Modifier.height(40.dp),
                    ) {
                        Text("Retry", fontWeight = FontWeight.SemiBold)
                    }
                    else -> {
                        Button(
                            onClick = { engine.start(context) },
                            enabled = !busy,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Lime,
                                contentColor = OnLime,
                                disabledContainerColor = Lime.copy(alpha = 0.3f),
                                disabledContentColor = OnLime.copy(alpha = 0.6f),
                            ),
                            contentPadding = PaddingValues(horizontal = 28.dp),
                            modifier = Modifier.height(42.dp),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = OnLime,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Rooting…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Rounded.PowerSettingsNew, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Root", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        AnimatedVisibility(
                            visible = busy,
                            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                            exit = fadeOut(tween(100)),
                        ) {
                            OutlinedButton(
                                onClick = { engine.cancel() },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Line),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text("Cancel", fontSize = 12.sp, color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RingButton(
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "ring")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "spin",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulse",
    )
    Box(Modifier.size(122.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val base = size.minDimension * 0.47f
            for (index in 0 until 24) {
                drawArc(
                    color = accent.copy(alpha = 0.55f),
                    startAngle = spin + index * 15f,
                    sweepAngle = 7f,
                    useCenter = false,
                    topLeft = Offset(c.x - base, c.y - base),
                    size = Size(base * 2f, base * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            if (active) {
                val radius = base * (0.35f + 0.65f * pulse)
                drawCircle(
                    color = accent.copy(alpha = (1f - pulse) * 0.45f),
                    radius = radius,
                    center = c,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(82.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.32f), Panel)),
                )
                .border(2.dp, accent.copy(alpha = 0.8f), CircleShape)
                .tap { onClick() },
            contentAlignment = Alignment.Center,
            content = { content() },
        )
    }
}

@Composable
private fun Chip(text: String) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier
            .clip(shape)
            .background(PanelHigh.copy(alpha = 0.9f))
            .border(1.dp, Line.copy(alpha = 0.8f), shape)
            .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
            color = TextSecondary,
        )
    }
}

@Composable
private fun BootCard(prefs: Prefs, onPrefs: (Prefs) -> Unit, modifier: Modifier = Modifier) {
    VoxelPanel(modifier, accent = Lime) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Root on boot", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(
                        "Runs once per boot, then again on the next one",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                }
                Switch(
                    checked = prefs.rootOnBoot,
                    onCheckedChange = { on ->
                        onPrefs(prefs.copy(rootOnBoot = on, crashStalls = 0))
                    },
                    colors = voxelSwitch(),
                )
            }
            AnimatedVisibility(
                visible = prefs.rootOnBoot,
                enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                exit = fadeOut(tween(120)),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelHigh)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(
                        if (prefs.crashStalls > 0) {
                            "A crash was seen - root on boot is paused for this boot " +
                                "(${prefs.crashStalls} in a row)"
                        } else {
                            "If a run crashes the headset, the next boot skips root; " +
                                "two crashes in a row turn it off"
                        },
                        fontSize = 10.sp,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HelperCard(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(false) }
    val start = "pgrep -f tmsvc >/dev/null 2>&1 || (nohup " +
        "/data/local/tmp/.tiramisu/tmsvc -l 127.0.0.1:29817 </dev/null >/dev/null 2>&1 &); true"
    val stop = "pkill -f tmsvc 2>/dev/null; true"
    val probe = "pgrep -f tmsvc >/dev/null 2>&1 && echo on || echo off"

    LaunchedEffect(Unit) {
        on = withContext(Dispatchers.IO) { TweakEngine.output(probe).trim() == "on" }
    }
    VoxelPanel(modifier, accent = Teal) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(if (on) Lime else TextSecondary.copy(alpha = 0.5f), 8, pulse = on)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Frida helper", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(
                        "Runs the injection bridge on 127.0.0.1:29817",
                        fontSize = 11.sp,
                        color = TextSecondary,
                    )
                }
                Switch(
                    checked = on,
                    onCheckedChange = { enable ->
                        on = enable
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                TweakEngine.runRoot(if (enable) start else stop)
                            }
                            delay(1000)
                            on = withContext(Dispatchers.IO) {
                                TweakEngine.output(probe).trim() == "on"
                            }
                        }
                    },
                    colors = voxelSwitch(),
                )
            }
        }
    }
}

@Composable
private fun LogCard(engine: RootEngine, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    VoxelPanel(modifier, accent = Teal) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(
                    if (engine.phase == EnginePhase.RUNNING) Amber else Teal,
                    8,
                    pulse = engine.phase == EnginePhase.RUNNING,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Engine log",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PanelHigh)
                        .tap(enabled = engine.logs.isNotEmpty()) {
                            val text = engine.logs.joinToString("\n") {
                                "${it.time} [${it.tag}] ${it.text}"
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Voxel Root log", text))
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy log",
                        tint = TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text("Copy", fontSize = 11.sp, color = TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                SmallButton("Save", enabled = engine.logs.isNotEmpty()) {
                    val saved = runCatching { LogStore.export(context) }.getOrNull()
                    val msg = if (saved != null) "Log saved to ${saved.absolutePath}" else "Could not save the log"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
                Spacer(Modifier.width(8.dp))
                SmallButton("Share", enabled = engine.logs.isNotEmpty()) {
                    if (!LogStore.share(context)) {
                        Toast.makeText(
                            context,
                            "No share app found - log copied to clipboard instead",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
                Spacer(Modifier.width(8.dp))
                SmallButton("GitHub", enabled = engine.logs.isNotEmpty()) {
                    val opened = LogStore.sendToGitHub(context)
                    Toast.makeText(
                        context,
                        if (opened) "Opened a GitHub issue with your log - press Submit"
                        else "Log copied - open github.com/dup3r-panther/voxel-root/issues",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            LogPane(engine.logs, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

private fun deviceLine(): String {
    val headset = Headset.detect()?.label ?: "Unknown headset"
    return "$headset · ${Build.DEVICE}".uppercase()
}

private fun kernelFamily(): String =
    System.getProperty("os.version")?.substringBefore("-") ?: "?"

// Made by dup3r
