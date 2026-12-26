package tir.am.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tir.am.TiramisuSettings
import tir.am.Tweaks
import tir.am.root.AdbClient
import tir.am.root.Runner

@Composable
fun RootScreen(
    runner: Runner,
    settings: TiramisuSettings,
    onSettingsChange: (TiramisuSettings) -> Unit,
    onOpenManager: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val phase = runner.phase
    val rooting = phase == Runner.Phase.RUNNING
    val done = phase == Runner.Phase.DONE && runner.rooted
    val failed = phase == Runner.Phase.FAILED

    DisposableEffect(rooting, settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn && rooting
        onDispose { view.keepScreenOn = false }
    }

    fun copyLogs() {
        val text = runner.logs.joinToString("\n") { "${it.time} [${it.tag}] ${it.message}" }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("tiramisu log", text))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(3f),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeroTile(
            runner = runner,
            rooting = rooting,
            done = done,
            failed = failed,
            onRoot = { runner.start(context) },
            onRetry = {
                runner.reset()
                runner.start(context)
            },
            onCancel = { runner.cancel() },
            onOpenManager = onOpenManager,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(7f),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BootTile(
            settings = settings,
            onChange = onSettingsChange,
            runner = runner,
            modifier = Modifier
                .weight(2f)
                .fillMaxHeight(),
        )
        Column(
            modifier = Modifier
                .weight(2f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LogTile(
                runner = runner,
                onCopy = { copyLogs() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(2f),
            )
            FridaTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }

        if (runner.error != null && !rooting) {
            NoteBanner(text = runner.error!!)
        }
    }

    runner.needForce?.let { bootId ->
        AlertDialog(
            onDismissRequest = { runner.needForce = null },
            title = { Text("Reboot recommended") },
            text = {
                Text(
                    "This boot already ran the exploit (boot_id ${bootId.take(8)}).\n\n" +
                        "Running it again on the same boot can crash or restart VR. For the best " +
                        "chance, reboot the headset, turn Wireless debugging back on, then tap ROOT.\n\n" +
                        "You can still force a retry at your own risk.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    runner.needForce = null
                    runner.start(context, force = true)
                }) { Text("RUN ANYWAY") }
            },
            dismissButton = {
                TextButton(onClick = { runner.needForce = null }) { Text("CANCEL") }
            },
        )
    }
}

@Composable
private fun HeroTile(
    runner: Runner,
    rooting: Boolean,
    done: Boolean,
    failed: Boolean,
    onRoot: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpenManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val successContainer = Color(0xFF2A3A2A)
    val circleColor by animateColorAsState(
        targetValue = when {
            done -> successContainer
            failed -> Color(0xFF3A201E)
            rooting -> MaterialTheme.colorScheme.primaryContainer
            else -> TiraCaramelSoft
        },
        label = "rootCircle",
    )
    val statusColor = when {
        done -> OkGreen
        failed -> ErrRed
        rooting -> TiraCaramel
        else -> MaterialTheme.colorScheme.onSurface
    }

    BentoTile(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(circleColor),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    done -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Rooted",
                        modifier = Modifier.size(48.dp),
                        tint = OkGreen,
                    )
                    failed -> Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Root failed",
                        modifier = Modifier.size(48.dp),
                        tint = ErrRed,
                    )
                    rooting -> CircularProgressIndicator(
                        modifier = Modifier.size(42.dp),
                        strokeWidth = 4.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    else -> WarningTriangle(
                        triangleColor = Color(0xFFEF6C00),
                        cutoutColor = Color(0xFFF7E9D2),
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = deviceLabel(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = when {
                        done -> "Rooted"
                        failed -> "Root failed"
                        rooting -> "Rooting..."
                        else -> "Not rooted"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                )
                Text(
                    text = when {
                        done -> "All set - a reboot returns things to normal"
                        failed -> "Something went wrong - try again"
                        rooting -> "Working on it - this takes a moment"
                        else -> "Tap Root to get started"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when {
                done -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Button(
                            onClick = onOpenManager,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            modifier = Modifier.height(42.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("SukiSU Nova", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onRoot,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            modifier = Modifier.height(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Run again",
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Run again", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                failed -> {
                    Button(
                        onClick = onRetry,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 26.dp),
                        modifier = Modifier.height(42.dp),
                    ) {
                        Text("Retry", style = MaterialTheme.typography.labelLarge)
                    }
                }
                else -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Button(
                            onClick = onRoot,
                            enabled = !rooting,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 30.dp),
                            modifier = Modifier.height(46.dp),
                        ) {
                            if (rooting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Rooting...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text("Root", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (rooting) {
                            OutlinedButton(
                                onClick = onCancel,
                                shape = CircleShape,
                                modifier = Modifier.height(36.dp),
                            ) { Text("Cancel", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }
        }
    }
}



private fun prepareBootRoot(context: Context, runner: Runner) {
    Thread {
        try {
            if (!Runner.instance.suAlive()) return@Thread
            AdbClient.ensureKey(context)
            val line = AdbClient.pubKeyLine(context) ?: return@Thread
            val cmd = "mkdir -p /data/misc/adb; touch /data/misc/adb/adb_keys; " +
                "grep -qF '${line.trim()}' /data/misc/adb/adb_keys || " +
                "echo '${line.trim()}' >> /data/misc/adb/adb_keys; " +
                "chmod 640 /data/misc/adb/adb_keys; stop adbd; start adbd"
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val code = p.waitFor()
            p.destroy()
            if (code == 0) {
                runner.log("OK", "boot root ready - adbd will launch the engine on every boot")
            } else {
                runner.log("ERR", "boot root setup failed (su exit $code)")
            }
        } catch (e: Exception) {
            runner.log("ERR", "boot root setup: ${e.message ?: "failed"}")
        }
    }.start()
}

@Composable
private fun FridaTile(modifier: Modifier = Modifier) {
    var on by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val startCmd = "pgrep -f tmsvc >/dev/null 2>&1 || " +
        "(nohup /data/local/tmp/.tiramisu/tmsvc -l 127.0.0.1:29817 </dev/null >/dev/null 2>&1 &); true"
    val stopCmd = "pkill -f tmsvc 2>/dev/null; true"

    LaunchedEffect(Unit) {
        val live = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Tweaks.runAsRootOutput("pgrep -f tmsvc >/dev/null 2>&1 && echo on || echo off")
        }.trim() == "on"
        on = live
    }

    BentoTile(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Text(
                text = "Launch Frida",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "starts the injection helper as root on a nonstandard local port",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Switch(
                checked = on,
                onCheckedChange = { enable ->
                    on = enable
                    scope.launch {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            Tweaks.runAsRoot(if (enable) startCmd else stopCmd)
                        }
                        kotlinx.coroutines.delay(1200)
                        val live = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            Tweaks.runAsRootOutput("pgrep -f tmsvc >/dev/null 2>&1 && echo on || echo off")
                        }.trim() == "on"
                        on = live
                    }
                },
            )
        }
    }
}

@Composable
private fun BootTile(
    settings: TiramisuSettings,
    onChange: (TiramisuSettings) -> Unit,
    runner: Runner,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    BentoTile(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Root on Boot",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Runs once per boot, and again on the next one",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.rootOnBoot,
                    onCheckedChange = { on ->
                        onChange(settings.copy(rootOnBoot = on))
                        if (on) prepareBootRoot(context, runner)
                    },
                )
            }
            if (settings.rootOnBoot) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = if (settings.crashStalls > 0)
                            "A crash was detected - root-on-boot is stalled this boot" +
                                " (${settings.crashStalls} in a row); two in a row turns it off"
                        else
                            "If a run takes the kernel down, the next boot skips root" +
                                " - two crashes in a row turn it off until you re-enable it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun LogTile(
    runner: Runner,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BentoTile(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Log Output",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCopy, enabled = runner.logs.isNotEmpty()) {
                    Text("Copy", style = MaterialTheme.typography.labelMedium)
                }
            }
            LogTerminal(
                lines = runner.logs.toList(),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                onCopy = onCopy,
            )
        }
    }
}

@Composable
internal fun BentoTile(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        content()
    }
}


@Composable
internal fun NoteBanner(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF3A201E),
        border = BorderStroke(1.dp, ErrRed.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = ErrRed,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

private fun deviceLabel(): String {
    val device = Build.DEVICE.trim()
    val product = Build.PRODUCT.trim()
    val model = Build.MODEL.trim()
    return when {
        product.length > device.length && product.startsWith(device, ignoreCase = true) -> product
        model.isNotBlank() && !model.equals(device, ignoreCase = true) -> "$model ($device)"
        device.isNotBlank() -> device
        else -> "unknown"
    }
}
