package com.voxel.root.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxel.root.core.LogEntry
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

// Voxel Root palette: obsidian panels with a lime/teal signal color.
val Ink = Color(0xFF0A0C0F)
val Panel = Color(0xFF12161C)
val PanelHigh = Color(0xFF1A2029)
val Line = Color(0xFF2A323E)
val TextPrimary = Color(0xFFF3F6F9)
val TextSecondary = Color(0xFF97A3B4)
val Lime = Color(0xFFC7F95C)
val OnLime = Color(0xFF101505)
val Teal = Color(0xFF4EE0C5)
val Amber = Color(0xFFFFB45A)
val Coral = Color(0xFFFF6F78)

@Composable
fun VoxelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lime,
            onPrimary = OnLime,
            primaryContainer = Color(0xFF2A3514),
            onPrimaryContainer = Color(0xFFE6FFB0),
            secondary = Teal,
            onSecondary = Color(0xFF04211C),
            secondaryContainer = PanelHigh,
            onSecondaryContainer = TextPrimary,
            tertiary = Amber,
            background = Ink,
            onBackground = TextPrimary,
            surface = Panel,
            onSurface = TextPrimary,
            surfaceVariant = PanelHigh,
            onSurfaceVariant = TextSecondary,
            surfaceContainerLowest = Color(0xFF07090B),
            surfaceContainerLow = Panel,
            surfaceContainer = Color(0xFF171D25),
            surfaceContainerHigh = PanelHigh,
            surfaceContainerHighest = Color(0xFF232B37),
            outline = Color(0xFF4A5566),
            outlineVariant = Line,
            error = Coral,
            onError = Color(0xFF2A080C),
        ),
        content = content,
    )
}

/** Short press feedback: the element dips a little when touched. */
@Composable
fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 650f),
        label = "tapScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/** Card with a gradient fill, thin border and a short accent stroke on the top edge. */
@Composable
fun VoxelPanel(
    modifier: Modifier = Modifier,
    accent: Color = Line,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(PanelHigh.copy(alpha = 0.94f), Panel.copy(alpha = 0.98f)),
                ),
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), Line, Line)),
                shape,
            )
            .drawBehind {
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.9f), accent.copy(alpha = 0f)),
                    ),
                    start = Offset(20.dp.toPx(), 0f),
                    end = Offset(minOf(size.width * 0.45f, 260.dp.toPx()), 0f),
                    strokeWidth = 2.dp.toPx(),
                )
            },
        content = content,
    )
}

@Composable
fun SmallButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(shape)
            .background(if (enabled) PanelHigh else PanelHigh.copy(alpha = 0.5f))
            .border(1.dp, Line, shape)
            .tap(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.5f),
        )
    }
}

/** Small status dot. With `pulse` on, it breathes between dim and bright. */
@Composable
fun Dot(color: Color, sizeDp: Int = 8, pulse: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "dot")
    val breath by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotBreath",
    )
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (pulse) breath else 1f)),
    )
}

@Composable
fun voxelSwitch() = SwitchDefaults.colors(
    checkedThumbColor = OnLime,
    checkedTrackColor = Lime,
    checkedBorderColor = Lime,
    uncheckedThumbColor = TextSecondary,
    uncheckedTrackColor = PanelHigh,
    uncheckedBorderColor = Line,
    disabledCheckedTrackColor = Lime.copy(alpha = 0.35f),
    disabledUncheckedTrackColor = PanelHigh,
)

/** Staggered entrance for the cards of a screen. */
@Composable
fun Appear(index: Int = 0, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(40L + index * 70L)
        shown = true
    }
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = fadeIn(tween(300)) +
            slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 12 } +
            scaleIn(tween(380, easing = FastOutSlowInEasing), initialScale = 0.95f),
        exit = fadeOut(tween(100)),
    ) {
        content()
    }
}

/** The Voxel Root cube mark. It sways slowly when `animate` is on. */
@Composable
fun VoxelMark(modifier: Modifier = Modifier, animate: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "mark")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "markPhase",
    )
    Canvas(modifier) {
        val c = center
        val s = size.minDimension * 0.36f
        val top = Offset(c.x, c.y - s)
        val upperRight = Offset(c.x + s * 0.92f, c.y - s * 0.42f)
        val mid = Offset(c.x, c.y + s * 0.08f)
        val upperLeft = Offset(c.x - s * 0.92f, c.y - s * 0.42f)
        val lowerRight = Offset(c.x + s * 0.92f, c.y + s * 0.5f)
        val bottom = Offset(c.x, c.y + s)
        val lowerLeft = Offset(c.x - s * 0.92f, c.y + s * 0.5f)
        val sway = if (animate) sin(phase * 2f * PI.toFloat()) * 9f else 0f
        rotate(degrees = sway, pivot = c) {
            fun face(a: Offset, b: Offset, d: Offset, e: Offset, color: Color) {
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    lineTo(b.x, b.y)
                    lineTo(d.x, d.y)
                    lineTo(e.x, e.y)
                    close()
                }
                drawPath(path, color)
            }
            face(top, upperRight, mid, upperLeft, Lime)
            face(upperLeft, mid, bottom, lowerLeft, Lime.copy(alpha = 0.55f))
            face(mid, upperRight, lowerRight, bottom, Teal.copy(alpha = 0.8f))
        }
    }
}

/** Full-window background: dark gradient, slow diagonal lines and two glow spots. */
@Composable
fun VoxelBackdrop(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "backdrop")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "drift",
    )
    val sway by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sway",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.linearGradient(
                listOf(Color(0xFF0B0F14), Color(0xFF080B0E), Color(0xFF0E1312)),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )
        val gap = 90.dp.toPx()
        val shift = (drift * gap) % gap
        var x = -h + shift
        while (x < w + h) {
            drawLine(Color.White.copy(alpha = 0.022f), Offset(x, 0f), Offset(x + h, h), 1f)
            x += gap
        }
        val spotA = Offset(w * (0.1f + 0.06f * sway), h * 0.12f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Lime.copy(alpha = 0.12f), Color.Transparent), center = spotA, radius = w * 0.5f),
            radius = w * 0.5f,
            center = spotA,
        )
        val spotB = Offset(w * (0.92f - 0.05f * sway), h * 0.92f)
        drawCircle(
            brush = Brush.radialGradient(listOf(Teal.copy(alpha = 0.10f), Color.Transparent), center = spotB, radius = w * 0.45f),
            radius = w * 0.45f,
            center = spotB,
        )
    }
}

@Composable
fun LogPane(logs: List<LogEntry>, modifier: Modifier = Modifier) {
    if (logs.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "No output yet",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = TextSecondary.copy(alpha = 0.6f),
            )
        }
        return
    }
    val state = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) state.animateScrollToItem(logs.lastIndex)
    }
    LazyColumn(state = state, modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        items(logs) { entry ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    entry.time,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = TextSecondary.copy(alpha = 0.65f),
                )
                Text(
                    entry.tag,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = logTagColor(entry.tag),
                    modifier = Modifier.width(40.dp),
                )
                Text(
                    entry.text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = TextPrimary,
                )
            }
        }
    }
}

fun logTagColor(tag: String): Color = when (tag) {
    "OK" -> Lime
    "ERR" -> Coral
    "WARN" -> Amber
    "STAGE" -> Teal
    else -> Color(0xFF9DC4FF)
}

/** First launch splash with the cube mark and a progress line. */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        go = true
        delay(1500)
        onDone()
    }
    val progress by animateFloatAsState(
        targetValue = if (go) 1f else 0f,
        animationSpec = tween(1350, easing = LinearOutSlowInEasing),
        label = "splashProgress",
    )
    Box(Modifier.fillMaxSize()) {
        VoxelBackdrop(Modifier.fillMaxSize())
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            VoxelMark(Modifier.size(96.dp), animate = true)
            Spacer(Modifier.height(2.dp))
            Text(
                "VOXEL ROOT",
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 7.sp,
                color = TextPrimary,
            )
            Text(
                "runtime root engine",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 2.sp,
                color = TextSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .width(180.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Line),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(Teal, Lime))),
                )
            }
        }
    }
}

// Made by dup3r
