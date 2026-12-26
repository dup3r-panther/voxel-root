package com.voxel.root.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.LogStore
import com.voxel.root.core.TweakEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ConsoleLine(val id: Int, val kind: Int, val text: String)

@Composable
fun ConsoleScreen() {
    val scope = rememberCoroutineScope()
    val lines = remember { mutableStateListOf<ConsoleLine>() }
    var nextId by remember { mutableStateOf(0) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var alive by remember { mutableStateOf<Boolean?>(null) }
    val listState = rememberLazyListState()

    fun emit(kind: Int, text: String) {
        lines.add(ConsoleLine(nextId++, kind, text))
        if (lines.size > 600) lines.removeRange(0, 200)
        LogStore.append(if (kind == 1) "CON" else "CMD", text)
    }

    fun send() {
        val command = input.trim()
        if (command.isEmpty() || busy) return
        input = ""
        emit(0, command)
        busy = true
        scope.launch {
            val started = System.currentTimeMillis()
            val (ok, out) = try {
                withContext(Dispatchers.IO) { TweakEngine.runRootResult(command) }
            } catch (e: Throwable) {
                false to (e.message ?: "command failed")
            }
            out.lines().filter { it.isNotBlank() }.forEach { emit(1, it) }
            val secs = (System.currentTimeMillis() - started) / 1000
            emit(2, if (ok) "done in ${secs}s" else "command failed")
            alive = ok
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        emit(1, "Voxel Root console · commands run as uid 0 over adb")
        val (ok, out) = withContext(Dispatchers.IO) { TweakEngine.runRootResult("id") }
        alive = ok
        if (ok) {
            out.lines().filter { it.isNotBlank() }.forEach { emit(1, it.trim()) }
            emit(1, "Root is live. Type a command.")
        } else {
            emit(2, "Root is not reachable. Run the root flow first.")
        }
    }
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
        VoxelPanel(Modifier.fillMaxSize(), accent = if (alive == true) Lime else Teal) {
            Column(
                Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Dot(
                        when {
                            busy -> Amber
                            alive == true -> Lime
                            alive == false -> Coral
                            else -> TextSecondary
                        },
                        8,
                        pulse = busy,
                    )
                    Text(
                        when {
                            busy -> "Running…"
                            alive == true -> "root shell live"
                            alive == false -> "root not reachable"
                            else -> "checking root…"
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    SmallButton("Clear") {
                        lines.clear()
                        emit(1, "Console cleared")
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(lines, key = { it.id }) { line ->
                        when (line.kind) {
                            0 -> Text(
                                "❯ ${line.text}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = Lime,
                                fontWeight = FontWeight.Bold,
                            )
                            2 -> Text(
                                "· ${line.text}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = TextSecondary,
                            )
                            else -> Text(
                                line.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = TextPrimary,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Ink.copy(alpha = 0.7f))
                        .border(1.dp, Line, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("❯", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Lime)
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        enabled = !busy,
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = TextPrimary,
                        ),
                        cursorBrush = SolidColor(Lime),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) {
                                    Text(
                                        "type a command",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = TextSecondary.copy(alpha = 0.6f),
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    SmallButton("Send", enabled = !busy && input.isNotBlank()) { send() }
                }
            }
        }
    }
}

// Made by dup3r
