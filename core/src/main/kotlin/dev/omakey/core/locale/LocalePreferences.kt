package dev.omakey.core.locale

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

data class LocaleSettings(
    /** Languages the user switches between, in switching order. Never empty. */
    val enabledIds: List<String> = listOf(KeyboardLocale.Default.id),
    /** The language chosen last; the keyboard opens in it. */
    val activeId: String = KeyboardLocale.Default.id,
    /** Chosen letter layout per language id, for languages that offer a choice. */
    val layoutChoices: Map<String, String> = emptyMap(),
    /** Letter layouts the user switched off, per language id. Everything is on until switched off,
     * so a newly installed language arrives with all of its layouts. */
    val disabledLayouts: Map<String, Set<String>> = emptyMap(),
    /** Layouts the user turned on among those a language keeps off until asked
     * ([KeyboardLocale.layoutsOffByDefault]), per language id. */
    val enabledExtraLayouts: Map<String, Set<String>> = emptyMap(),
) {
    fun disabledLayoutsOf(localeId: String): Set<String> = disabledLayouts[localeId].orEmpty()

    /** Every layout of [locale] that is off: switched off by the user, or off by default and not
     * turned on. */
    fun layoutsOffFor(locale: KeyboardLocale): Set<String> =
        disabledLayoutsOf(locale.id) + (locale.layoutsOffByDefault - enabledExtraLayouts[locale.id].orEmpty())
}

/** Which languages are enabled, and which one is active. */
class LocalePreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<LocaleSettings> = store.settings

    fun close() = store.close()

    fun setEnabled(ids: List<String>) {
        val cleaned = ids.distinct().ifEmpty { listOf(KeyboardLocale.Default.id) }
        store.edit { putString(KEY_ENABLED, cleaned.joinToString(SEPARATOR)) }
    }

    fun setLayoutChoice(localeId: String, layoutId: String) {
        val choices = settings.value.layoutChoices + (localeId to layoutId)
        store.edit { putString(KEY_LAYOUTS, choices.entries.joinToString(SEPARATOR) { "${it.key}=${it.value}" }) }
    }

    /** [offByDefault]: whether [layoutId] is one of its language's
     * [KeyboardLocale.layoutsOffByDefault], whose on/off is kept as an opt-in instead. */
    fun setLayoutEnabled(localeId: String, layoutId: String, enabled: Boolean, offByDefault: Boolean = false) {
        val disabled = settings.value.disabledLayoutsOf(localeId).let { if (enabled || offByDefault) it - layoutId else it + layoutId }
        val extra = settings.value.enabledExtraLayouts[localeId].orEmpty().let { if (enabled && offByDefault) it + layoutId else it - layoutId }
        val allDisabled = (settings.value.disabledLayouts + (localeId to disabled)).filterValues { it.isNotEmpty() }
        val allExtra = (settings.value.enabledExtraLayouts + (localeId to extra)).filterValues { it.isNotEmpty() }
        store.edit {
            putString(KEY_DISABLED_LAYOUTS, encode(allDisabled))
            putString(KEY_ENABLED_EXTRA_LAYOUTS, encode(allExtra))
        }
    }

    private fun encode(map: Map<String, Set<String>>): String =
        map.flatMap { (locale, layouts) -> layouts.map { "$locale=$it" } }.joinToString(SEPARATOR)

    private fun decode(stored: String?): Map<String, Set<String>> =
        stored.orEmpty().split(SEPARATOR)
            .mapNotNull { entry -> entry.split('=').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    fun setActive(id: String) {
        store.edit { putString(KEY_ACTIVE, id) }
    }

    private fun load(prefs: SharedPreferences): LocaleSettings {
        val enabled = prefs.getString(KEY_ENABLED, null)
            ?.split(SEPARATOR)?.filter { it.isNotBlank() }
            ?.ifEmpty { null }
            ?: listOf(KeyboardLocale.Default.id)
        return LocaleSettings(
            enabledIds = enabled,
            activeId = prefs.getString(KEY_ACTIVE, null) ?: enabled.first(),
            layoutChoices = prefs.getString(KEY_LAYOUTS, null).orEmpty().split(SEPARATOR)
                .mapNotNull { entry -> entry.split('=').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                .toMap(),
            disabledLayouts = decode(prefs.getString(KEY_DISABLED_LAYOUTS, null)),
            enabledExtraLayouts = decode(prefs.getString(KEY_ENABLED_EXTRA_LAYOUTS, null)),
        )
    }

    private companion object {
        const val PREFS_NAME = "omakey_locale_prefs"
        const val KEY_ENABLED = "enabled_locales"
        const val KEY_ACTIVE = "active_locale"
        const val KEY_LAYOUTS = "layout_choices"
        const val KEY_DISABLED_LAYOUTS = "disabled_layouts"
        const val KEY_ENABLED_EXTRA_LAYOUTS = "enabled_extra_layouts"
        const val SEPARATOR = ","
    }
}
