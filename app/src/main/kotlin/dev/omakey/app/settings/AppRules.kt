package dev.omakey.app.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.omakey.app.design.ButtonKind
import dev.omakey.app.design.EmptyState
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.OmakeyButton
import dev.omakey.app.design.OmakeyField
import dev.omakey.app.design.Radius
import dev.omakey.app.design.RowTrailing
import dev.omakey.app.design.SectionLabel
import dev.omakey.app.design.SettingsCard
import dev.omakey.app.design.SettingsRowLayout
import dev.omakey.core.apps.AppRule
import dev.omakey.core.apps.PerAppPreferences
import dev.omakey.core.icons.OmakeyIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Settings → Privacy → App rules (research 3.4; mock: docs/internal/mocks/privacy-stats-app-rules-mock.html).
 * Opt-in: an app is listed only once the user adds it. Add app shows the apps the keyboard recently
 * typed in first, then every app with a launcher icon (the manifest's <queries> makes those
 * visible without QUERY_ALL_PACKAGES).
 */

/** An app as Add app lists it. */
internal data class InstalledApp(val packageName: String, val label: String)

/** Apps with a launcher icon, by name, without omakey itself. Call off the main thread. */
internal fun launchableApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { InstalledApp(it.packageName, pm.getApplicationLabel(it).toString()) }
        .sortedBy { it.label.lowercase() }
}

/** [packageName]'s current name on this phone, or null when it isn't installed (or isn't visible). */
internal fun appLabel(context: Context, packageName: String): String? = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrNull()

/** The app's icon, loaded off the main thread; a letter tile stands in until then, or for good if
 * the app is gone. */
@Composable
internal fun AppIcon(packageName: String, label: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 40.dp.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
                drawable.setBounds(0, 0, px, px)
                drawable.draw(android.graphics.Canvas(bitmap))
                bitmap.asImageBitmap()
            }.getOrNull()
        }
    }
    val c = Omakey.colors
    Box(modifier.size(40.dp), contentAlignment = Alignment.Center) {
        val bitmap = icon
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
        } else {
            Box(Modifier.size(40.dp).background(c.tonal, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Text(label.take(1).uppercase(), style = Omakey.type.label, color = c.ink)
            }
        }
    }
}

/** What a rule changes, as short labels: the chips under its row. */
internal fun ruleSummary(rule: AppRule, languageName: (String) -> String): List<String> = listOfNotNull(
    "No autocorrect".takeIf { rule.autocorrectOff },
    "Always incognito".takeIf { rule.incognito },
    rule.language?.let(languageName),
)

@Composable
private fun Chip(text: String) {
    Text(
        text,
        style = Omakey.type.caption,
        color = Omakey.colors.ink,
        modifier = Modifier.background(Omakey.colors.tonal, RoundedCornerShape(Radius.key)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** The App rules page: the user's rules, one row each, and Add app. */
@Composable
internal fun AppRulesOverlay(
    /** Enabled languages as (id, name), for a rule's fixed language. */
    languages: List<Pair<String, String>>,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { PerAppPreferences(context.applicationContext) }
    DisposableEffect(prefs) { onDispose { prefs.close() } }
    val settings by prefs.settings.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    val names = languages.toMap()
    val c = Omakey.colors

    if (adding) {
        AddAppPage(
            prefs = prefs,
            languageName = { names[it] ?: it },
            onPicked = { app ->
                prefs.addRule(app.packageName, app.label)
                adding = false
                open = app.packageName
            },
            onClose = { adding = false },
        )
    } else {
        BackHandler(onBack = onClose)
        OverlayPage(title = "App rules", onBack = onClose) {
            item {
                Text(
                    "Change how the keyboard behaves in one app. Apps not listed here use your normal settings.",
                    style = Omakey.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (settings.rules.isEmpty()) {
                item {
                    SettingsCard {
                        EmptyState(
                            OmakeyIcons.LayoutGrid,
                            "No app rules yet. Add an app to turn off autocorrect there, keep it incognito, or give it its own language.",
                        ) { OmakeyButton("Add app", { adding = true }, kind = ButtonKind.Primary, icon = OmakeyIcons.Plus) }
                    }
                }
            } else {
                item {
                    SettingsCard(dividerInset = 70.dp) {
                        settings.rules.forEach { rule ->
                            val label = appLabel(context, rule.packageName) ?: rule.label.ifBlank { rule.packageName }
                            SettingsRowLayout(
                                title = label,
                                leading = { AppIcon(rule.packageName, label) },
                                trailing = RowTrailing.Chevron,
                                below = {
                                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ruleSummary(rule) { names[it] ?: it }.forEach { Chip(it) }
                                    }
                                },
                                modifier = Modifier.clickable(role = Role.Button) { open = rule.packageName },
                            )
                        }
                    }
                }
                item { OmakeyButton("Add app", { adding = true }, kind = ButtonKind.Tonal, icon = OmakeyIcons.Plus, modifier = Modifier.fillMaxWidth()) }
            }
        }
    }

    open?.let { pkg ->
        val rule = settings.rule(pkg)
        if (rule == null) {
            open = null
        } else {
            AppRuleSheet(
                rule = rule,
                label = appLabel(context, pkg) ?: rule.label.ifBlank { pkg },
                languages = languages,
                rememberLanguage = settings.rememberLanguage,
                remembered = settings.seenApp(pkg)?.lastLanguage,
                onChange = { change -> prefs.updateRule(pkg, change) },
                onRemove = { prefs.removeRule(pkg); open = null },
                onDismiss = { prefs.removeRuleIfEmpty(pkg); open = null },
            )
        }
    }
}

/** Add app: recently typed-in apps first, then every app with a launcher icon, with search. */
@Composable
private fun AddAppPage(prefs: PerAppPreferences, languageName: (String) -> String, onPicked: (InstalledApp) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val settings by prefs.settings.collectAsState()
    var query by remember { mutableStateOf("") }
    val all by produceState<List<InstalledApp>?>(null) { value = withContext(Dispatchers.IO) { launchableApps(context) } }
    val installed = all.orEmpty()
    val byPackage = installed.associateBy { it.packageName }
    // Recent ones by their current name; an app since uninstalled drops out.
    val recent = settings.seen.mapNotNull { byPackage[it.packageName] }
    val q = query.trim().lowercase()
    fun matches(app: InstalledApp) = q.isEmpty() || app.label.lowercase().contains(q)
    val recentShown = recent.filter(::matches)
    val othersShown = installed.filter { matches(it) && it !in recent }

    @Composable
    fun AppRow(app: InstalledApp) {
        val hasRule = settings.rule(app.packageName) != null
        // What it remembered, so a wrong one can be seen and fixed by adding the app.
        val remembered = settings.seenApp(app.packageName)?.lastLanguage?.takeIf { settings.rememberLanguage }
        SettingsRowLayout(
            title = app.label,
            description = when {
                hasRule -> "Has a rule"
                remembered != null -> "Opens in ${languageName(remembered)}"
                else -> null
            },
            leading = { AppIcon(app.packageName, app.label) },
            modifier = Modifier
                .alpha(if (hasRule) 0.55f else 1f)
                .clickable(enabled = !hasRule, role = Role.Button) { onPicked(app) },
        )
    }

    OverlayPage(title = "Add app", onBack = onClose) {
        item {
            OmakeyField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search apps",
                leading = { Icon(OmakeyIcons.Search, null, tint = Omakey.colors.subtle, modifier = Modifier.size(20.dp)) },
            )
        }
        if (all == null) {
            item { Text("Loading apps…", style = Omakey.type.body, color = Omakey.colors.muted, modifier = Modifier.padding(4.dp)) }
        }
        if (recentShown.isNotEmpty()) {
            item { SectionLabel("Recently typed in") }
            item { SettingsCard(dividerInset = 70.dp) { recentShown.forEach { AppRow(it) } } }
        }
        if (othersShown.isNotEmpty()) {
            item { SectionLabel(if (recentShown.isEmpty()) "Apps" else "All apps") }
            // One card per 40 apps: a single card holding hundreds of rows can't be lazily laid out.
            items(othersShown.chunked(40)) { chunk -> SettingsCard(dividerInset = 70.dp) { chunk.forEach { AppRow(it) } } }
        }
        if (all != null && recentShown.isEmpty() && othersShown.isEmpty()) {
            item { Text("No app called “$query”.", style = Omakey.type.body, color = Omakey.colors.muted, modifier = Modifier.padding(4.dp)) }
        }
    }
}

/** One app's settings, as a bottom sheet: autocorrect, incognito and language together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRuleSheet(
    rule: AppRule,
    label: String,
    languages: List<Pair<String, String>>,
    rememberLanguage: Boolean,
    /** The language this app remembered from the user switching there, if any. */
    remembered: String?,
    onChange: ((AppRule) -> AppRule) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Omakey.colors
    var choosingLanguage by remember { mutableStateOf(false) }
    fun nameOf(id: String) = languages.firstOrNull { it.first == id }?.second ?: id
    val followLabel = when {
        !rememberLanguage -> "Keyboard's current"
        remembered != null -> "Last used here · ${nameOf(remembered)}"
        else -> "Last used here"
    }
    val languageName = rule.language?.let(::nameOf) ?: followLabel
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.ground,
        contentColor = c.ink,
        shape = RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).background(c.hairline, CircleShape)) },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIcon(rule.packageName, label)
                Column {
                    Text(label, style = Omakey.type.title, color = c.ink, modifier = Modifier.semantics { heading() })
                    Text(rule.packageName, style = Omakey.type.caption, color = c.subtle)
                }
            }
            SettingsCard {
                SettingsRowLayout(
                    title = "Autocorrect",
                    description = if (rule.autocorrectOff) "Off in this app. Suggestions still show." else "As in your settings",
                    trailing = RowTrailing.Switch(!rule.autocorrectOff),
                    modifier = Modifier.clickable(role = Role.Switch) { onChange { it.copy(autocorrectOff = !it.autocorrectOff) } },
                )
                SettingsRowLayout(
                    title = "Always incognito",
                    description = "Learn nothing here, and keep no clipboard history",
                    trailing = RowTrailing.Switch(rule.incognito),
                    modifier = Modifier.clickable(role = Role.Switch) { onChange { it.copy(incognito = !it.incognito) } },
                )
                if (languages.size > 1) {
                    SettingsRowLayout(
                        title = "Language",
                        description = "What this app opens in",
                        trailing = RowTrailing.Value(languageName),
                        modifier = Modifier.clickable(role = Role.Button) { choosingLanguage = !choosingLanguage },
                    )
                    if (choosingLanguage) {
                        (listOf<Pair<String?, String>>(null to followLabel) + languages).forEach { (id, name) ->
                            SettingsRowLayout(
                                title = name,
                                horizontalPadding = 32.dp,
                                trailing = if (rule.language == id) {
                                    RowTrailing.Custom { Icon(OmakeyIcons.Check, null, tint = c.accent, modifier = Modifier.size(20.dp)) }
                                } else RowTrailing.None,
                                modifier = Modifier.clickable(role = Role.RadioButton) {
                                    onChange { it.copy(language = id) }
                                    choosingLanguage = false
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            OmakeyButton("Remove rule", onRemove, kind = ButtonKind.Destructive, modifier = Modifier.fillMaxWidth())
        }
    }
}
