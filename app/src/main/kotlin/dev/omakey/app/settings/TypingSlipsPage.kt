package dev.omakey.app.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.omakey.app.design.ButtonKind
import dev.omakey.app.design.ConfirmSheet
import dev.omakey.app.design.EmptyState
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.OmakeyButton
import dev.omakey.core.icons.OmakeyIcons
import dev.omakey.app.design.Radius
import dev.omakey.app.design.RowTrailing
import dev.omakey.app.design.SettingsCard
import dev.omakey.app.design.SettingsRowLayout
import dev.omakey.core.db.LearnedWordEdits
import dev.omakey.core.db.WordDao
import dev.omakey.core.locale.LanguageProfile
import dev.omakey.core.predict.LearnedWordsSignal
import dev.omakey.core.stats.TypingSlip
import dev.omakey.core.stats.TypingSlipsPreferences
import kotlinx.coroutines.launch

/*
 * Settings → Privacy → Typing statistics → Typing slips (mock:
 * docs/internal/mocks/typing-slips-mock.html): the words the keyboard got wrong for this person,
 * kept only on the phone and only once turned on.
 */

@Composable
internal fun TypingSlipsOverlay(
    wordDao: WordDao,
    /** The rules of the language a slip happened in, for keeping its word. */
    profileOf: (localeId: String) -> LanguageProfile,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { TypingSlipsPreferences(context.applicationContext) }
    DisposableEffect(prefs) { onDispose { prefs.close() } }
    val signal = remember { LearnedWordsSignal(context) }
    DisposableEffect(signal) { onDispose { signal.close() } }
    val slips by prefs.slips.collectAsState()
    val ranked = slips.ranked
    var opened by remember { mutableStateOf<TypingSlip?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    OverlayPage(title = "Typing slips", onBack = onClose) {
        item {
            SettingsCard {
                SettingsRowLayout(
                    title = "Note typing slips",
                    description = "Stays on this phone. Never in password fields or incognito.",
                    trailing = RowTrailing.Switch(slips.enabled),
                    modifier = Modifier.clickable(role = Role.Switch) { prefs.setEnabled(!slips.enabled) },
                )
            }
        }
        if (ranked.isEmpty()) {
            item {
                EmptyState(
                    OmakeyIcons.Undo,
                    if (slips.enabled) "Nothing noted yet. When you undo a fix, or delete a word and type it again, it shows up here."
                    else "Turn this on to see which words the keyboard gets wrong for you. Only the words are kept, never the sentence.",
                )
            }
        } else {
            item {
                SettingsCard {
                    ranked.forEach { slip ->
                        SettingsRowLayout(
                            title = "${slip.from} → ${slip.to}",
                            description = timesText(slip.count),
                            trailing = RowTrailing.Custom { SlipChip(if (slip.kind == TypingSlip.UNDONE) "You undid it" else "You retyped it") },
                            modifier = Modifier.clickable(role = Role.Button) { opened = slip },
                        )
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OmakeyButton("Share list", {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, slipsAsText(ranked))
                        context.startActivity(Intent.createChooser(send, null))
                    }, kind = ButtonKind.Tonal, height = 40.dp)
                    OmakeyButton("Clear list", { confirmClear = true }, kind = ButtonKind.Destructive, height = 40.dp)
                }
            }
        }
    }

    opened?.let { slip ->
        // Only a word the keyboard changed can be kept from being changed; one the user replaced was the mistake.
        val keep = if (slip.kind == TypingSlip.UNDONE) LearnedWordEdits.normalise(slip.from, profileOf(slip.locale)) else null
        fun removeIt() {
            prefs.remove(slip)
            opened = null
        }
        ConfirmSheet(
            title = "${slip.from} → ${slip.to}",
            message = if (slip.kind == TypingSlip.UNDONE) "omakey changed it, and you changed it back." else "You deleted the first word and typed the second.",
            confirmLabel = if (keep != null) "Always keep “${slip.from}”" else "Remove from list",
            onConfirm = {
                if (keep != null) scope.launch {
                    val existing = wordDao.findExact(slip.locale, keep.word)
                    wordDao.upsert(LearnedWordEdits.added(existing, keep, slip.locale, System.currentTimeMillis()))
                    signal.bump()
                }
                removeIt()
            },
            onDismiss = { opened = null },
            dismissLabel = if (keep != null) "Remove from list" else "Close",
            onDismissButton = { if (keep != null) removeIt() else opened = null },
        ) {
            SettingsCard(modifier = Modifier.padding(top = 8.dp)) {
                SettingsRowLayout(title = "Happened", trailing = RowTrailing.Value(timesText(slip.count)))
                SettingsRowLayout(title = "Last time", trailing = RowTrailing.Value(if (android.text.format.DateUtils.isToday(slip.lastMs)) "Today" else shortDate(slip.lastMs)))
            }
        }
    }

    if (confirmClear) {
        ConfirmSheet(
            title = "Clear the list?",
            message = "Every noted slip is removed. New ones are noted while this is on.",
            confirmLabel = "Clear",
            destructive = true,
            onConfirm = { prefs.clear(); confirmClear = false },
            onDismiss = { confirmClear = false },
        )
    }
}

private fun timesText(count: Int) = if (count == 1) "Once" else "$count times"

/** What Share sends: one line per slip, nothing else about the user or the phone. */
internal fun slipsAsText(slips: List<TypingSlip>): String = slips.joinToString("\n", prefix = "omakey typing slips\n") {
    "${it.from} → ${it.to}, ${timesText(it.count).lowercase()}, ${if (it.kind == TypingSlip.UNDONE) "undone" else "retyped"} (${it.locale})"
}

@Composable
private fun SlipChip(text: String) {
    Text(
        text,
        style = Omakey.type.caption,
        color = Omakey.colors.ink,
        modifier = Modifier.background(Omakey.colors.tonal, RoundedCornerShape(Radius.key)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
