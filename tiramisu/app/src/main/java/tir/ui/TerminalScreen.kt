package tir.am.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedReader
import java.io.InputStreamReader

private val TermBg = Color(0xFF0B0D10)
private val TermPanel = Color(0xFF12151B)
private val TermFg = Color(0xFFD7E0E8)
private val TermDim = Color(0xFF6B7684)
private val TermPrompt = Color(0xFFE8A54B)
private val TermOk = Color(0xFF7FB08A)
private val TermErr = Color(0xFFE06C5A)

private object RootShell {
    
    
    val lines = mutableStateListOf<Pair<Int, String>>()
    val history = mutableStateListOf<String>()
    var alive by mutableStateOf(false)
    var busy by mutableStateOf(false)
    @Volatile private var runId = 0

    fun emit(kind: Int, text: String) {
        lines.add(kind to text)
        if (lines.size > 1200) lines.removeRange(0, 400)
    }

    fun start() {
        emit(1, "tiramisu root console - commands run as uid 0 over adb")
        emit(1, "")
        Thread {
            val (ok, out) = tir.am.Tweaks.runAsRootChecked("id")
            alive = ok
            if (ok) {
                out.trim().lines().forEach { if (it.isNotBlank()) emit(1, it) }
                emit(1, "root live - type a command")
            } else {
                emit(2, "root not reachable - run the exploit first")
            }
        }.start()
    }

    fun send(cmd: String) {
        emit(0, cmd)
        if (history.isEmpty() || history.last() != cmd) history.add(cmd)
        if (busy) {
            emit(2, "still running the last command - Ctrl-C to cancel")
            return
        }
        if (!alive) {
            emit(2, "root not reachable")
            return
        }
        busy = true
        val id = ++runId
        Thread {
            val t0 = System.currentTimeMillis()
            val (ok, out) = try {
                tir.am.Tweaks.runAsRootChecked(cmd)
            } catch (e: Throwable) {
                false to (e.message ?: "command failed")
            }
            if (id != runId) return@Thread  
            for (line in out.lines()) {
                if (line.isNotBlank()) emit(1, line)
            }
            emit(2, if (ok) "exit 0 (${(System.currentTimeMillis() - t0) / 1000}s)" else "exit 1")
            busy = false
        }.start()
    }

    fun ctrlC() {
        runId++
        busy = false
        emit(2, "^C")
    }
}

@Composable
fun TerminalScreen(modifier: Modifier = Modifier) {
    val listState = rememberScrollState()
    var input by remember { mutableStateOf("") }
    var histIdx by remember { mutableStateOf(-1) }
    val started = remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!RootShell.alive && !started.value) {
            started.value = true
            RootShell.start()
        }
    }
    LaunchedEffect(RootShell.lines.size) {
        listState.animateScrollTo(listState.maxValue)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = TermBg,
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Terminal",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TermFg,
                    )
                    Text(
                        text = if (RootShell.busy) "running..." else if (RootShell.alive) "root shell live - uid 0 over adb" else "root not reachable",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (RootShell.busy) TermPrompt else if (RootShell.alive) TermOk else TermErr,
                    )
                }
                TextButton(onClick = { RootShell.start() }) {
                    Text(if (RootShell.alive) "Restart" else "Start", color = TermPrompt)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(TermPanel, RoundedCornerShape(12.dp))
                    .verticalScroll(listState)
                    .padding(10.dp),
            ) {
                if (RootShell.lines.isEmpty()) {
                    Text(
                        text = "type a command - it runs as uid 0 over adb",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = TermDim,
                    )
                }
                for ((kind, text) in RootShell.lines) {
                    Text(
                        text = when (kind) {
                            0 -> "\u276f $text"
                            2 -> "! $text"
                            else -> text
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = when (kind) {
                            0 -> TermPrompt
                            2 -> TermErr
                            else -> TermFg
                        },
                        fontWeight = if (kind == 0) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                QuickKey("↑") {
                    if (RootShell.history.isNotEmpty()) {
                        histIdx = if (histIdx == -1) RootShell.history.size - 1
                        else (histIdx - 1).coerceAtLeast(0)
                        input = RootShell.history[histIdx]
                    }
                }
                QuickKey("↓") {
                    if (histIdx != -1) {
                        histIdx = (histIdx + 1).coerceAtMost(RootShell.history.size - 1)
                        input = RootShell.history.getOrNull(histIdx) ?: ""
                        if (histIdx >= RootShell.history.size - 1) histIdx = -1
                    }
                }
                QuickKey("Ctrl-C") { RootShell.ctrlC() }
                QuickKey("Clear") { RootShell.lines.clear() }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TermPanel, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "tiramisu:/ #",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TermPrompt,
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        color = TermFg,
                        fontSize = 13.sp,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (input.isNotBlank() && RootShell.alive) {
                                RootShell.send(input)
                                histIdx = -1
                                input = ""
                            }
                        },
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun QuickKey(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .background(TermPanel, RoundedCornerShape(10.dp)),
    ) {
        Text(label, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = TermFg)
    }
}
