package tir.am.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tir.am.TWEAKS
import tir.am.TWEAK_CATEGORIES
import tir.am.Tweak
import tir.am.TweakCategory
import tir.am.TweakKind
import tir.am.TweakSub
import tir.am.Tweaks

private val BentoSpacing = 10.dp
private val BentoVPadTop = 4.dp
private val BentoVPadBottom = 18.dp

@Composable
fun TweaksScreen(
    category: TweakCategory?,
    onCategoryChange: (TweakCategory?) -> Unit,
    sub: TweakSub?,
    onSubChange: (TweakSub?) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { Tweaks.prefs(context) }
    var failed by remember { mutableStateOf<String?>(null) }


    Column(modifier = Modifier.fillMaxSize()) {
        failed?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = ErrRed,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        val cat = category
        val currentSub = sub

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = Pair(cat, currentSub),
                transitionSpec = {
                    val forward = depthOf(targetState) > depthOf(initialState)
                    (
                        if (forward) slideInHorizontally(tween(260)) { it / 4 }
                        else slideInHorizontally(tween(260)) { -it / 4 }
                    ) + fadeIn(tween(240)) togetherWith (
                        if (forward) slideOutHorizontally(tween(200)) { -it / 4 }
                        else slideOutHorizontally(tween(200)) { it / 4 }
                    ) + fadeOut(tween(150))
                },
                label = "tweaks",
            ) { nav ->
                val c = nav.first as TweakCategory?
                val s = nav.second as TweakSub?
                val level: Int = when { c == null -> 1; s == null -> 2; else -> 3 }
                val cats = TWEAK_CATEGORIES
                val subs: List<TweakSub> = c?.subs ?: emptyList()
                val tws: List<Tweak> =
                    if (level == 3) TWEAKS.filter { it.category == c!!.id && it.sub == s!!.id }
                    else emptyList()
                val count = when (level) { 1 -> cats.size; 2 -> subs.size; else -> tws.size }
            val rows = ((count + 1) / 2).coerceAtLeast(1)
            val odd = count % 2 == 1
            val tileHeight =
                ((maxHeight - BentoVPadTop - BentoVPadBottom - BentoSpacing * (rows - 1)) / rows)
                    .coerceAtLeast(96.dp)

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(BentoSpacing),
                verticalArrangement = Arrangement.spacedBy(BentoSpacing),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = BentoVPadTop,
                    bottom = BentoVPadBottom,
                ),
                modifier = Modifier.fillMaxSize(),
            ) {
                when (level) {
                    1 -> items(cats, key = { "c-${it.id}" },
                        span = { if (odd && it == cats.last()) GridItemSpan(2) else GridItemSpan(1) }) { c ->
                        BentoCategoryTile(
                            title = c.label,
                            desc = c.desc,
                            modifier = Modifier.fillMaxWidth().height(tileHeight),
                            onClick = { onCategoryChange(c) },
                        )
                    }
                    2 -> items(subs, key = { "s-${it.id}" },
                        span = { if (odd && it == subs.last()) GridItemSpan(2) else GridItemSpan(1) }) { s ->
                        BentoCategoryTile(
                            title = s.label,
                            desc = s.desc,
                            modifier = Modifier.fillMaxWidth().height(tileHeight),
                            onClick = { onSubChange(s) },
                        )
                    }
                    else -> items(tws, key = { "t-${it.id}" },
                        span = { if (odd && it == tws.last()) GridItemSpan(2) else GridItemSpan(1) }) { tweak ->
                        TweakTile(
                            tweak = tweak,
                            prefs = prefs,
                            context = context,
                            modifier = Modifier.fillMaxWidth().height(tileHeight),
                            onResult = { ok ->
                                failed = if (ok) null else "su did not answer - tap ROOT on the main screen"
                            },
                        )
                    }
                }
            }
            }
        }
    }
}

private fun depthOf(nav: Pair<Any?, Any?>): Int =
    (if (nav.first != null) 1 else 0) + (if (nav.second != null) 1 else 0)


@Composable
private fun TweakTile(
    tweak: Tweak,
    prefs: android.content.SharedPreferences,
    context: android.content.Context,
    modifier: Modifier = Modifier,
    onResult: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tweak.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = tweak.desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (tweak.kind) {
                TweakKind.TOGGLE -> {
                    var on by remember { mutableStateOf(Tweaks.enabled(prefs, tweak.id)) }
                    Switch(
                        checked = on,
                        onCheckedChange = { want ->
                            val ok = Tweaks.set(context, tweak, want)
                            on = ok && want
                            onResult(ok)
                        },
                    )
                }
                TweakKind.ACTION -> {
                    Button(
                        onClick = {
                            val ok = Tweaks.run(context, tweak)
                            onResult(ok)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Run")
                    }
                }
            }
        }
    }
}
@Composable
fun BentoCategoryTile(
    title: String,
    desc: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = TiraCaramel,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

