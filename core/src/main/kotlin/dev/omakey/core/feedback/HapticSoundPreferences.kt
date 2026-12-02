package dev.omakey.core.feedback

import android.content.Context
import android.content.SharedPreferences
import dev.omakey.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.StateFlow

/** Stored sound-choice ids. Packs themselves are [SoundPacks]; these four are the ids older
 * versions wrote, kept because install-default pins (`InstallDefaults`) and phones still hold them.
 * [SoundPacks.byId] maps each to its pack. */
object SoundChoices {
    const val CRISP = "click_crisp"
    const val DEEP = "click_deep"
    const val SOFT = "click_soft"
    const val CLASSIC = "click_classic"

    const val DEFAULT = SoundPacks.DEFAULT
}

data class HapticSoundSettings(
    val hapticEnabled: Boolean = true,
    /** 0..1 — maps to vibration amplitude (and, modestly, duration) at the point of use, since
     * "how strong the tick feels" is what users actually want to tune, not a raw millisecond
     * value they have no intuition for. */
    val hapticStrength: Float = DEFAULT_HAPTIC_STRENGTH,
    val soundEnabled: Boolean = true,
    val soundChoice: String = SoundChoices.DEFAULT,
    /** 0..1 multiplier applied on top of each keypress/swipe's own base volume — same "let the
     * user tune the felt intensity, not a value they have no intuition for" reasoning as
     * [hapticStrength]. */
    val soundVolume: Float = DEFAULT_SOUND_VOLUME,
    /** Debug builds only: play haptics as if the motor were this tier, to feel the budget-phone
     * tiers on a flagship. Null = the phone's real tier. Ignored in release builds. */
    val debugForceTier: HapticTier? = null,
) {
    companion object {
        const val DEFAULT_HAPTIC_STRENGTH = 0.35f
        const val MIN_HAPTIC_STRENGTH = 0.1f
        const val MAX_HAPTIC_STRENGTH = 1.0f
        const val DEFAULT_SOUND_VOLUME = 0.5f
        const val MIN_SOUND_VOLUME = 0.1f
        const val MAX_SOUND_VOLUME = 1.0f
    }
}

/** Persists haptic/sound feedback settings. Same SharedPreferences + cross-instance-sync pattern
 * as the other *Preferences classes — see ThemeRepository for why the change listener is load
 * bearing, not decorative: the Settings Activity and the IME service each construct their own
 * instance of this class, and only the listener keeps them in sync live. */
class HapticSoundPreferences(context: Context) {
    private val store = PreferenceStore(context, PREFS_NAME, ::load)
    val settings: StateFlow<HapticSoundSettings> = store.settings

    fun setHapticEnabled(enabled: Boolean) = update { it.copy(hapticEnabled = enabled) }

    fun setHapticStrength(value: Float) {
        update {
            it.copy(
                hapticStrength = value.coerceIn(
                    HapticSoundSettings.MIN_HAPTIC_STRENGTH,
                    HapticSoundSettings.MAX_HAPTIC_STRENGTH,
                ),
            )
        }
    }

    fun setSoundEnabled(enabled: Boolean) = update { it.copy(soundEnabled = enabled) }

    fun setSoundChoice(choice: String) = update { it.copy(soundChoice = choice) }

    fun setDebugForceTier(tier: HapticTier?) = update { it.copy(debugForceTier = tier) }

    fun setSoundVolume(value: Float) {
        update {
            it.copy(
                soundVolume = value.coerceIn(
                    HapticSoundSettings.MIN_SOUND_VOLUME,
                    HapticSoundSettings.MAX_SOUND_VOLUME,
                ),
            )
        }
    }

    private fun update(transform: (HapticSoundSettings) -> HapticSoundSettings) {
        val next = transform(store.settings.value)
        store.edit {
            putBoolean(KEY_HAPTIC_ENABLED, next.hapticEnabled)
            putFloat(KEY_HAPTIC_STRENGTH, next.hapticStrength)
            putBoolean(KEY_SOUND_ENABLED, next.soundEnabled)
            putString(KEY_SOUND_CHOICE, next.soundChoice)
            putFloat(KEY_SOUND_VOLUME, next.soundVolume)
            putString(KEY_DEBUG_FORCE_TIER, next.debugForceTier?.name)
        }
    }

    fun close() = store.close()

    private fun load(prefs: SharedPreferences) = HapticSoundSettings(
        hapticEnabled = prefs.getBoolean(KEY_HAPTIC_ENABLED, true),
        hapticStrength = prefs.getFloat(KEY_HAPTIC_STRENGTH, HapticSoundSettings.DEFAULT_HAPTIC_STRENGTH),
        soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true),
        soundChoice = prefs.getString(KEY_SOUND_CHOICE, SoundChoices.DEFAULT) ?: SoundChoices.DEFAULT,
        soundVolume = prefs.getFloat(KEY_SOUND_VOLUME, HapticSoundSettings.DEFAULT_SOUND_VOLUME),
        debugForceTier = prefs.getString(KEY_DEBUG_FORCE_TIER, null)?.let { name -> HapticTier.entries.firstOrNull { it.name == name } },
    )

    internal companion object {
        const val PREFS_NAME = "omakey_haptic_sound_prefs"
        const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        const val KEY_HAPTIC_STRENGTH = "haptic_strength"
        const val KEY_SOUND_ENABLED = "sound_enabled"
        const val KEY_SOUND_CHOICE = "sound_choice"
        const val KEY_SOUND_VOLUME = "sound_volume"
        const val KEY_DEBUG_FORCE_TIER = "debug_force_haptic_tier"
    }
}
