package dev.omakey.core.apps

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the user set for one app (research 3.4), in Settings → Privacy → App rules. Only apps the
 * user added have one: nothing is listed just because it was typed in. Keyed by package name,
 * which is all `EditorInfo` gives.
 */
@Serializable
data class AppRule(
    val packageName: String,
    /** The app's name when the rule was added, for when Settings can no longer read it. */
    val label: String = "",
    /** No autocorrect in this app (a terminal, a code editor). Suggestions still show. */
    val autocorrectOff: Boolean = false,
    /** Always incognito here (a banking app): nothing learned, no clipboard history. */
    val incognito: Boolean = false,
    /** A language this app always opens in; null follows [PerAppSettings.rememberLanguage]. */
    val language: String? = null,
) {
    /** Nothing differs from the keyboard's normal behaviour: the rule can go. */
    val isEmpty: Boolean get() = !autocorrectOff && !incognito && language == null
}

/** An app the keyboard has typed in, newest first: the top of Add app's list, and where the
 * language last used there is remembered (research 6.5). Kept on the phone and backed up only
 * with Settings. */
@Serializable
data class SeenApp(
    val packageName: String,
    val label: String = "",
    val lastSeenMs: Long = 0,
    val lastLanguage: String? = null,
)

@Serializable
data class PerAppSettings(
    /** Each app opens in the language last used there. On by default: it only acts on apps where
     * the user switched language themselves. */
    val rememberLanguage: Boolean = true,
    val rules: List<AppRule> = emptyList(),
    /** Newest first, at most [MAX_SEEN]. */
    val seen: List<SeenApp> = emptyList(),
) {
    fun rule(packageName: String?): AppRule? = packageName?.let { p -> rules.firstOrNull { it.packageName == p } }
    fun seenApp(packageName: String?): SeenApp? = packageName?.let { p -> seen.firstOrNull { it.packageName == p } }

    /** [packageName] moved to the front of [seen], dropping the oldest past [MAX_SEEN]. A blank
     * [label] keeps the one read before. */
    fun withSeen(packageName: String, label: String, now: Long): PerAppSettings {
        val old = seenApp(packageName)
        val entry = (old ?: SeenApp(packageName)).copy(label = label.ifBlank { old?.label.orEmpty() }, lastSeenMs = now)
        return copy(seen = (listOf(entry) + seen.filter { it.packageName != packageName }).take(MAX_SEEN))
    }

    fun withLastLanguage(packageName: String, language: String): PerAppSettings =
        copy(seen = seen.map { if (it.packageName == packageName) it.copy(lastLanguage = language) else it })

    /** The apps that remembered a language. */
    val rememberedCount: Int get() = seen.count { it.lastLanguage != null }

    /** Every remembered language dropped; the apps stay in [seen]. */
    fun withoutRememberedLanguages(): PerAppSettings = copy(seen = seen.map { it.copy(lastLanguage = null) })

    /** [change] applied to [packageName]'s rule, created with [label] if there is none. */
    fun withRule(packageName: String, label: String = "", change: (AppRule) -> AppRule = { it }): PerAppSettings {
        val existing = rule(packageName)
        val next = change(existing ?: AppRule(packageName, label))
        return copy(rules = if (existing == null) rules + next else rules.map { if (it.packageName == packageName) next else it })
    }

    fun withoutRule(packageName: String): PerAppSettings = copy(rules = rules.filter { it.packageName != packageName })

    /**
     * The language a field in [packageName] opens in, among [enabledIds]: what the field asks for
     * ([hinted]) wins, then the app's fixed language, then the one last used there (when
     * [rememberLanguage]), else null (the keyboard's last choice).
     */
    fun languageFor(packageName: String?, hinted: String?, enabledIds: List<String>): String? =
        hinted?.takeIf { it in enabledIds }
            ?: rule(packageName)?.language?.takeIf { it in enabledIds }
            ?: seenApp(packageName)?.lastLanguage?.takeIf { rememberLanguage && it in enabledIds }

    companion object {
        const val MAX_SEEN = 30
    }
}

/** [PerAppSettings], stored as one JSON string. */
class PerAppPreferences(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<PerAppSettings> = store.settings

    /** A field opened in [packageName]. Writes only when it wasn't already the most recent. */
    fun recordSeen(packageName: String, label: String) {
        val first = settings.value.seen.firstOrNull()
        if (first?.packageName == packageName && (label.isBlank() || first.label == label)) return
        save(settings.value.withSeen(packageName, label, clock()))
    }

    /** The user switched to [language] while typing in [packageName]. */
    fun rememberLanguage(packageName: String, language: String) {
        val current = settings.value
        if (current.seenApp(packageName)?.lastLanguage == language) return
        save(current.withSeen(packageName, "", clock()).withLastLanguage(packageName, language))
    }

    fun addRule(packageName: String, label: String) = save(settings.value.withRule(packageName, label))
    fun updateRule(packageName: String, change: (AppRule) -> AppRule) = save(settings.value.withRule(packageName, change = change))
    fun removeRule(packageName: String) = save(settings.value.withoutRule(packageName))

    /** Drops [packageName]'s rule if it no longer changes anything (the sheet closing on one). */
    fun removeRuleIfEmpty(packageName: String) {
        if (settings.value.rule(packageName)?.isEmpty == true) removeRule(packageName)
    }

    fun forgetRememberedLanguages() = save(settings.value.withoutRememberedLanguages())

    fun setRememberLanguage(on: Boolean) = save(settings.value.copy(rememberLanguage = on))

    private fun save(next: PerAppSettings) = store.edit { putString(KEY, JSON.encodeToString(PerAppSettings.serializer(), next)) }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences): PerAppSettings =
        prefs.getString(KEY, null)?.let { runCatching { JSON.decodeFromString(PerAppSettings.serializer(), it) }.getOrNull() }
            ?: PerAppSettings()

    private companion object {
        const val PREFS_NAME = "omakey_per_app_prefs"
        const val KEY = "apps"
        // Stored data: a newer build's fields must not break an older one (AGENTS.md invariant 6).
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
