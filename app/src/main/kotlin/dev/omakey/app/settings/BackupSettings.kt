package dev.omakey.app.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.omakey.app.backup.BackupManager
import dev.omakey.app.backup.RestoreOutcome
import dev.omakey.app.design.ConfirmSheet
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.OmakeySwitch
import dev.omakey.core.backup.BackupContents
import dev.omakey.core.backup.BackupPart
import dev.omakey.core.backup.BackupReadResult
import dev.omakey.core.backup.RestorePlanner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings → Privacy → Backup: save the keyboard to a `.omakey` file and restore one, choosing the
 * parts each way, with a heads-up before a restore changes anything
 * (docs/superpowers/specs/2026-12-10-backup-restore-design.md).
 */
@Composable
internal fun BackupSection(manager: BackupManager) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    // Backing up: the parts sheet, then the system's save screen.
    var available by remember { mutableStateOf<Map<BackupPart, String?>?>(null) }
    var toSave by remember { mutableStateOf<Set<BackupPart>>(emptySet()) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val parts = toSave
        scope.launch {
            busy = "Backing up…"
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { manager.backUp(it, parts) } }.isSuccess
            }
            busy = null
            message = if (ok) "Backed up. Keep the file somewhere safe: restore it after reinstalling or on a new phone." else "Couldn't write the file."
        }
    }

    // Restoring: the system's open screen, then the heads-up.
    var opened by remember { mutableStateOf<BackupContents?>(null) }
    var hasOwnData by remember { mutableStateOf(true) }
    var outcome by remember { mutableStateOf<RestoreOutcome?>(null) }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = "Reading the backup…"
            val result = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.use { manager.open(it) } }.getOrDefault(BackupReadResult.NotABackup)
            }
            hasOwnData = manager.hasOwnData()
            busy = null
            when (result) {
                is BackupReadResult.Ok -> opened = result.contents
                BackupReadResult.NotABackup -> message = "This isn't an omakey backup."
                is BackupReadResult.TooNew -> message = "Made by a newer omakey (${result.appVersion}). Update omakey first."
            }
        }
    }

    ClickableSettingRow(
        key = SettingKey.BACK_UP,
        description = "Settings, themes, words, snippets, clipboard and languages, in one .omakey file.",
        onClick = {
            if (busy != null) return@ClickableSettingRow
            scope.launch {
                val found = manager.available()
                toSave = found.filterValues { it != null }.keys
                available = found
            }
        },
    )
    ClickableSettingRow(
        key = SettingKey.RESTORE,
        description = "From a .omakey file. You choose what to bring back first.",
        onClick = { if (busy == null) openLauncher.launch(arrayOf("*/*")) },
    )
    busy?.let { SettingDescription(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }

    available?.let { found ->
        ConfirmSheet(
            title = "Back up to a file",
            message = null,
            confirmLabel = "Save",
            confirmEnabled = toSave.isNotEmpty(),
            onConfirm = {
                available = null
                saveLauncher.launch("omakey-backup-${LocalDate.now()}.omakey")
            },
            onDismiss = { available = null },
            dismissLabel = "Cancel",
        ) {
            BackupPart.entries.forEach { part ->
                val detail = found[part]
                PartRow(
                    title = part.title,
                    detail = detail ?: "Nothing to save",
                    checked = part in toSave,
                    enabled = detail != null,
                    onChange = { on -> toSave = if (on) toSave + part else toSave - part },
                )
            }
            Text(
                "The file isn't password-protected: it holds your learned words, snippets and clipboard in readable form. Secret snippets aren't saved.",
                style = Omakey.type.caption,
                color = Omakey.colors.muted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    opened?.let { contents ->
        var chosen by remember(contents) { mutableStateOf(contents.parts) }
        val summaries = remember(contents) { RestorePlanner.summaries(contents) { manager.displayName(it) } }
        val installed = remember(contents) { manager.installedPacks().toSet() }
        val plan = RestorePlanner.plan(contents, chosen, installed)
        val made = DateTimeFormatter.ofPattern("d MMM yyyy").format(Instant.ofEpochMilli(contents.manifest.createdAt).atZone(ZoneId.systemDefault()))
        ConfirmSheet(
            title = "Restore this backup?",
            message = "Made $made by omakey ${contents.manifest.appVersion}",
            confirmLabel = "Restore",
            confirmEnabled = plan.chosen.isNotEmpty(),
            destructive = hasOwnData,
            dismissLabel = "Keep what's here",
            onConfirm = {
                opened = null
                scope.launch {
                    busy = "Restoring…"
                    outcome = runCatching { manager.restore(contents, plan) }.getOrNull()
                    busy = null
                    if (outcome == null) message = "Couldn't restore. Nothing on this keyboard was changed."
                }
            },
            onDismiss = {
                opened = null
                manager.discard()
            },
        ) {
            summaries.forEach { s ->
                PartRow(
                    title = s.part.title,
                    detail = s.detail,
                    checked = s.part in chosen,
                    enabled = true,
                    onChange = { on -> chosen = if (on) chosen + s.part else chosen - s.part },
                )
            }
            Text(headsUp(plan.kept, plan.packsToRemove.map { manager.displayName(it) }, hasOwnData), style = Omakey.type.body, color = Omakey.colors.muted, modifier = Modifier.padding(top = 8.dp))
        }
    }

    outcome?.let { done ->
        val lines = buildList {
            add("Restored.")
            if (done.secretsToReenter.isNotEmpty()) add("Re-enter these secret snippets: ${done.secretsToReenter.joinToString(", ")}.")
            if (done.packsSkipped.isNotEmpty()) add("Couldn't restore ${done.packsSkipped.joinToString(", ")}: get them from Languages.")
        }
        ConfirmSheet(
            title = "Backup restored",
            message = lines.joinToString("\n\n"),
            confirmLabel = if (done.secretsToReenter.isNotEmpty()) "Open Snippets" else "Done",
            onConfirm = {
                outcome = null
                if (done.secretsToReenter.isNotEmpty()) openSnippets(context)
            },
            onDismiss = { outcome = null },
            dismissLabel = "Close",
        )
    }

    message?.let { text ->
        ConfirmSheet(title = "Backup", message = text, confirmLabel = "OK", onConfirm = { message = null }, onDismiss = { message = null }, dismissLabel = "Close")
    }
}

/** The heads-up under the restore sheet's parts: what restoring replaces, what stays. */
internal fun headsUp(kept: Set<BackupPart>, removedLanguages: List<String>, hasOwnData: Boolean): String = buildList {
    add("These replace what this keyboard has now for the parts ticked.")
    if (hasOwnData && kept.isNotEmpty()) {
        val names = BackupPart.entries.filter { it in kept }.map { it.title }
        add("${names.joinToString(", ")} ${if (names.size == 1) "stays" else "stay"} as ${if (names.size == 1) "it is" else "they are"}.")
    }
    if (removedLanguages.isNotEmpty()) add("${removedLanguages.joinToString(", ")} will be removed.")
    add("What's replaced can't be brought back.")
}.joinToString(" ")

@Composable
private fun PartRow(title: String, detail: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Omakey.type.body, color = if (enabled) Omakey.colors.ink else Omakey.colors.muted)
            Text(detail, style = Omakey.type.caption, color = Omakey.colors.muted)
        }
        OmakeySwitch(checked = checked, enabled = enabled)
    }
}
