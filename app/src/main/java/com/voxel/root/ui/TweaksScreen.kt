package com.voxel.root.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.TWEAK_CATEGORIES
import com.voxel.root.core.TWEAKS
import com.voxel.root.core.Tweak
import com.voxel.root.core.TweakEngine
import com.voxel.root.core.TweakKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TweaksScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var categoryId by rememberSaveable { mutableStateOf(TWEAK_CATEGORIES.first().id) }
    val category = TWEAK_CATEGORIES.firstOrNull { it.id == categoryId } ?: TWEAK_CATEGORIES.first()
    val states = remember { mutableStateMapOf<String, Boolean>() }
    val busy = remember { mutableStateMapOf<String, Boolean>() }
    var note by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(categoryId) {
        for (tweak in TWEAKS) states[tweak.id] = TweakEngine.isEnabled(context, tweak.id)
    }

    fun toggle(tweak: Tweak, on: Boolean) {
        if (busy[tweak.id] == true) return
        busy[tweak.id] = true
        note = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) { TweakEngine.set(context, tweak, on) }
            states[tweak.id] = if (ok) on else TweakEngine.isEnabled(context, tweak.id)
            busy[tweak.id] = false
            if (!ok) note = "Could not change ${tweak.label}. Is root live?"
        }
    }

    fun run(tweak: Tweak) {
        if (busy[tweak.id] == true) return
        busy[tweak.id] = true
        note = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) { TweakEngine.runAction(tweak) }
            busy[tweak.id] = false
            note = if (ok) "${tweak.label} done" else "${tweak.label} failed. Is root live?"
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TWEAK_CATEGORIES.forEach { item ->
                val active = item.id == categoryId
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .clip(shape)
                        .background(if (active) Lime.copy(alpha = 0.14f) else PanelHigh.copy(alpha = 0.85f))
                        .border(1.dp, if (active) Lime.copy(alpha = 0.55f) else Line, shape)
                        .tap { categoryId = item.id }
                        .padding(horizontal = 15.dp, vertical = 8.dp),
                ) {
                    Text(
                        item.label,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) Lime else TextSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(category.blurb, fontSize = 11.sp, color = TextSecondary)
        note?.let { message ->
            Text(message, fontSize = 11.sp, color = Amber, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            category.groups.forEach { group ->
                val tweaks = TWEAKS.filter { it.category == category.id && it.group == group.name }
                if (tweaks.isEmpty()) return@forEach
                item(key = "group-${group.name}") {
                    Column(Modifier.padding(top = 4.dp)) {
                        Text(
                            group.name.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                            color = Teal,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(group.blurb, fontSize = 11.sp, color = TextSecondary)
                    }
                }
                items(tweaks, key = { it.id }) { tweak ->
                    TweakRow(
                        tweak = tweak,
                        on = states[tweak.id] == true,
                        busy = busy[tweak.id] == true,
                        onToggle = { toggle(tweak, it) },
                        onRun = { run(tweak) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TweakRow(
    tweak: Tweak,
    on: Boolean,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onRun: () -> Unit,
) {
    VoxelPanel(accent = if (tweak.kind == TweakKind.TOGGLE && on) Lime else Line) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tweak.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(tweak.desc, fontSize = 11.sp, lineHeight = 15.sp, color = TextSecondary)
            }
            if (tweak.kind == TweakKind.TOGGLE) {
                Switch(
                    checked = on,
                    onCheckedChange = onToggle,
                    enabled = !busy,
                    colors = voxelSwitch(),
                )
            } else {
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier
                        .clip(shape)
                        .background(Lime.copy(alpha = if (busy) 0.08f else 0.16f))
                        .border(1.dp, Lime.copy(alpha = 0.5f), shape)
                        .tap(enabled = !busy) { onRun() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (busy) "Running…" else "Run",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (busy) TextSecondary else Lime,
                    )
                }
            }
        }
    }
}

// Made by dup3r
