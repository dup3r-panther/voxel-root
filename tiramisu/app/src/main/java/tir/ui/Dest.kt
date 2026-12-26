package tir.am.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

enum class Dest(val label: String, val shortLabel: String, val icon: ImageVector) {
    ROOT("Root", "Root", Icons.Rounded.Security),
    SCRIPTS("Scripts", "Scripts", Icons.Rounded.Code),
    TWEAKS("Tweaks", "Tweaks", Icons.Rounded.Tune),
    TERMINAL("Terminal", "Shell", Icons.Rounded.Terminal),
    SETTINGS("Settings", "Settings", Icons.Rounded.Settings),
    ADB("ADB", "ADB", Icons.Rounded.Wifi);

    companion object {
        val primary: List<Dest> = listOf(ROOT, SCRIPTS, TWEAKS, TERMINAL, SETTINGS, ADB)
    }
}
