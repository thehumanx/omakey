package dev.omakey.app.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.app.design.ConfirmSheet
import dev.omakey.app.design.Figtree
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.RowTrailing
import dev.omakey.app.design.SettingsCard
import dev.omakey.app.design.SettingsRowLayout
import dev.omakey.core.stats.TypingSlipsPreferences
import dev.omakey.core.stats.TypingStatsPreferences

/*
 * Settings → Privacy → Typing statistics (research 11.7; mock:
 * docs/internal/mocks/privacy-stats-app-rules-mock.html, screen 2). One large number, three
 * smaller ones, and the two controls at the bottom.
 */

private val HeroNumber = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 48.sp, lineHeight = 52.sp, letterSpacing = (-1).sp)

@Composable
internal fun TypingStatsOverlay(onOpenSlips: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val prefs = remember { TypingStatsPreferences(context.applicationContext) }
    DisposableEffect(prefs) { onDispose { prefs.close() } }
    val stats by prefs.stats.collectAsState()
    val slipsPrefs = remember { TypingSlipsPreferences(context.applicationContext) }
    DisposableEffect(slipsPrefs) { onDispose { slipsPrefs.close() } }
    val slips by slipsPrefs.slips.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }
    val c = Omakey.colors
    val number = remember { java.text.NumberFormat.getIntegerInstance() }

    OverlayPage(title = "Typing statistics", onBack = onClose) {
        item {
            SettingsCard(modifier = Modifier.alpha(if (stats.enabled) 1f else 0.5f)) {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp)) {
                    Text(number.format(stats.words), style = HeroNumber, color = c.ink)
                    Text("words typed", style = Omakey.type.body, color = c.muted)
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    listOf(
                        stats.corrections to "typos fixed",
                        stats.suggestionsUsed to "suggestions used",
                        stats.keystrokesSaved to "letters saved",
                    ).forEachIndexed { i, (value, label) ->
                        if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(c.hairline))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 14.dp)) {
                            Text(number.format(value), style = Omakey.type.title, color = c.ink, maxLines = 1)
                            Text(label, style = Omakey.type.caption, color = c.muted)
                        }
                    }
                }
            }
        }
        item {
            Text(
                when {
                    !stats.enabled -> "Paused"
                    stats.sinceMs == 0L -> "Nothing counted yet"
                    else -> "Since ${java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG).format(java.util.Date(stats.sinceMs))}"
                },
                style = Omakey.type.caption, color = c.subtle, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item {
            Text(
                "Only these counts are kept, never what you typed or where. Nothing is counted while incognito. " +
                    "Letters saved are the ones tapped suggestions typed for you.",
                style = Omakey.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item {
            SettingsCard(modifier = Modifier.padding(top = 12.dp)) {
                SettingsRowLayout(
                    title = "Count my typing",
                    trailing = RowTrailing.Switch(stats.enabled),
                    modifier = Modifier.clickable(role = Role.Switch) { prefs.setEnabled(!stats.enabled) },
                )
                SettingsRowLayout(
                    title = "Reset counts",
                    modifier = Modifier.clickable(role = Role.Button) { confirmReset = true },
                    leading = null,
                )
            }
        }
        item {
            SettingsCard {
                SettingsRowLayout(
                    title = "Typing slips",
                    description = when {
                        !slips.enabled -> "Off"
                        slips.list.isEmpty() -> "Nothing noted yet"
                        else -> "${number.format(slips.list.size)} noted"
                    },
                    trailing = RowTrailing.Chevron,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onOpenSlips),
                )
            }
        }
    }
    if (confirmReset) {
        ConfirmSheet(
            title = "Reset typing statistics?",
            message = "Every count goes back to zero and starts again from today.",
            confirmLabel = "Reset",
            destructive = true,
            onConfirm = { prefs.reset(); confirmReset = false },
            onDismiss = { confirmReset = false },
        )
    }
}
