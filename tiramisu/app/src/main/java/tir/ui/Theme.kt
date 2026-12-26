package tir.am.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.withFrameNanos


val TiraCaramel = Color(0xFFECC291)
val TiraCaramelDim = Color(0xFFB98F5E)
val TiraCaramelSoft = Color(0xFF3D2E1C)
val TiraBackground = Color(0xFF14100C)
val TiraCard = Color(0xFF1D1710)
val TiraCardHigh = Color(0xFF251D14)
val TiraOutline = Color(0xFF2E241A)
val TiraText = Color(0xFFFFFFFF)
val TiraTextDim = Color(0xFFD6CCBE)
val TiraCocoa = Color(0xFF171210)
val TiraCocoaHigh = Color(0xFF2A2117)
val TiraAmber = Color(0xFFF0B85A)
val TiraRed = Color(0xFFE4675F)
val TiraBlue = Color(0xFF6FB3E0)


private class Shock(val center: Offset, val startNanos: Long)

private const val SHOCK_DURATION_MS = 450L
private val ShockColor = TiraCaramel

@Composable
fun ShockwaveHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shocks = remember { mutableStateListOf<Shock>() }
    var frameTick by remember { mutableLongStateOf(0L) }


    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            if (shocks.isEmpty()) continue
            frameTick = System.nanoTime()
            shocks.removeAll {
                (System.nanoTime() - it.startNanos) > SHOCK_DURATION_MS * 1_000_000
            }
        }
    }

    Box(
        modifier

            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes
                            .firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
                        shocks.add(Shock(down.position, System.nanoTime()))
                    }
                }
            },
    ) {
        content()
        Canvas(Modifier.matchParentSize()) {
            @Suppress("UNUSED_EXPRESSION") frameTick
            val now = System.nanoTime()
            val stroke = 4.dp.toPx()
            for (shock in shocks) {
                val t = ((now - shock.startNanos) / (SHOCK_DURATION_MS * 1_000_000f))
                    .coerceIn(0f, 1f)

                val k = 1f - (1f - t) * (1f - t)
                val radius = (24.dp + 190.dp * k).toPx()

                drawCircle(
                    color = ShockColor.copy(alpha = (1f - t) * 0.12f),
                    radius = radius,
                    center = shock.center,
                )
                drawCircle(
                    color = ShockColor.copy(alpha = (1f - t) * 0.60f),
                    radius = radius,
                    center = shock.center,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}


private val NoIndication: androidx.compose.foundation.IndicationNodeFactory =
    object : androidx.compose.foundation.IndicationNodeFactory {
        override fun create(source: InteractionSource): Modifier.Node = NoOpNode
        override fun equals(other: Any?) = other === this
        override fun hashCode() = javaClass.hashCode()
    }

private object NoOpNode : Modifier.Node()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TiramisuTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides NoIndication,

        LocalRippleConfiguration provides null,
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = TiraCaramel,
                onPrimary = Color(0xFF241708),
                primaryContainer = TiraCaramelSoft,
                onPrimaryContainer = Color(0xFFF7E3C6),
                secondary = TiraCaramel.copy(alpha = 0.80f),
                onSecondary = Color(0xFF241708),
                secondaryContainer = TiraCardHigh,
                onSecondaryContainer = TiraText,
                tertiary = TiraAmber,
                background = TiraBackground,
                onBackground = TiraText,
                surface = TiraCocoa,
                onSurface = TiraText,
                surfaceVariant = TiraCardHigh,
                onSurfaceVariant = TiraTextDim,
                surfaceContainerLowest = Color(0xFF0D0A07),
                surfaceContainerLow = TiraCard,
                surfaceContainer = Color(0xFF221A12),
                surfaceContainerHigh = TiraCardHigh,
                surfaceContainerHighest = Color(0xFF33291C),
                outline = Color(0xFF5C4E3C),
                outlineVariant = TiraOutline,
                error = TiraRed,
                onError = Color(0xFF2A0A08),
            ),
            content = content,
        )
    }
}
