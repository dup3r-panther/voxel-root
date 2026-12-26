package tir.am.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tir.am.TiramisuSettings

enum class SettingsPage { ROOT, AFTER_ROOT, ABOUT }


data class SettingsGroup(
    val label: String,
    val desc: String,
    val rows: List<SettingsRowSpec>,
)

data class SettingsRowSpec(
    val title: String,
    val desc: String,
    val kind: Kind,
) {
    enum class Kind { OPEN_MANAGER, KEEP_SCREEN_ON,
        VERSION, ROOT_TYPE, ABOUT_TEXT }
}

private val BentoSpacing = 10.dp
private val BentoVPadTop = 4.dp
private val BentoVPadBottom = 18.dp

@Composable
fun SettingsScreen(
    settings: TiramisuSettings,
    onChange: (TiramisuSettings) -> Unit,
    page: SettingsPage?,
    onPageChange: (SettingsPage?) -> Unit,
    group: SettingsGroup?,
    onGroupChange: (SettingsGroup?) -> Unit,
) {

    val cat = page
    val currentGroup = group

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = Pair(cat, currentGroup),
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
                label = "settings",
            ) { nav ->
            val p = nav.first as SettingsPage?
            val g = nav.second as SettingsGroup?
            val level: Int = when { p == null -> 1; g == null -> 2; else -> 3 }
            val tiles: List<Any> = when (level) {
                1 -> categoryTiles
                2 -> groupsFor(p!!)
                else -> g!!.rows
            }
            val rows = ((tiles.size + 1) / 2).coerceAtLeast(1)
            val odd = tiles.size % 2 == 1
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
                    1 -> items(tiles as List<Triple<SettingsPage, String, String>>, key = { it.first.name },
                        span = { if (odd && it == tiles.last()) GridItemSpan(2) else GridItemSpan(1) }) { (p, title, desc) ->
                        BentoCategoryTile(
                            title = title,
                            desc = desc,
                            modifier = Modifier.fillMaxWidth().height(tileHeight),
                            onClick = { onPageChange(p) },
                        )
                    }
                    2 -> items(tiles as List<SettingsGroup>, key = { it.label },
                        span = { if (odd && it == tiles.last()) GridItemSpan(2) else GridItemSpan(1) }) { g ->
                        BentoCategoryTile(
                            title = g.label,
                            desc = g.desc,
                            modifier = Modifier.fillMaxWidth().height(tileHeight),
                            onClick = { onGroupChange(g) },
                        )
                    }
                    else -> items(tiles as List<SettingsRowSpec>, key = { it.title.ifBlank { "about-text" } },
                        span = { if (odd && it == tiles.last()) GridItemSpan(2) else GridItemSpan(1) }) { row ->
                        SettingsRowTile(row, settings, onChange, Modifier.fillMaxWidth().height(tileHeight))
                    }
                }
            }
            }
        }
}

private fun depthOf(nav: Pair<Any?, Any?>): Int =
    (if (nav.first != null) 1 else 0) + (if (nav.second != null) 1 else 0)

private val categoryTiles = listOf(
    Triple(SettingsPage.AFTER_ROOT, "After Root", "Manager, open it, reboot"),
    Triple(SettingsPage.ABOUT, "About", "Version and behavior"),
)

private fun groupsFor(page: SettingsPage): List<SettingsGroup> = when (page) {
    SettingsPage.AFTER_ROOT -> listOf(
        SettingsGroup("Manager", "SukiSU Nova install and launch", listOf(
            SettingsRowSpec("Open Manager", "Jumps into SukiSU Nova once root is verified", SettingsRowSpec.Kind.OPEN_MANAGER),
        )),
        SettingsGroup("System Behavior", "What happens right after the run", listOf(
            SettingsRowSpec("Keep Screen On", "Holds the display awake while rooting", SettingsRowSpec.Kind.KEEP_SCREEN_ON),
        )),
    )
    else -> listOf(
        SettingsGroup("Info", "Version and behavior", listOf(
            SettingsRowSpec("Version", "", SettingsRowSpec.Kind.VERSION),
            SettingsRowSpec("Root Type", "", SettingsRowSpec.Kind.ROOT_TYPE),
            SettingsRowSpec("", "Tiramisu roots the headset at runtime - nothing is written to the system partition, and a reboot clears root.", SettingsRowSpec.Kind.ABOUT_TEXT),
        )),
    )
}

@Composable
private fun SettingsRowTile(
    row: SettingsRowSpec,
    settings: TiramisuSettings,
    onChange: (TiramisuSettings) -> Unit,
    modifier: Modifier = Modifier,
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
            when (row.kind) {
                SettingsRowSpec.Kind.ABOUT_TEXT -> {
                    Text(
                        text = row.desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SettingsRowSpec.Kind.VERSION -> {
                    Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("0.1.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SettingsRowSpec.Kind.ROOT_TYPE -> {
                    Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("Per-boot", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            row.desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    when (row.kind) {
                        SettingsRowSpec.Kind.OPEN_MANAGER -> RowToggle(settings.autoOpenManager) { onChange(settings.copy(autoOpenManager = it)) }
                        SettingsRowSpec.Kind.KEEP_SCREEN_ON -> RowToggle(settings.keepScreenOn) { onChange(settings.copy(keepScreenOn = it)) }
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun RowToggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(checked = checked, onCheckedChange = onChange)
}
