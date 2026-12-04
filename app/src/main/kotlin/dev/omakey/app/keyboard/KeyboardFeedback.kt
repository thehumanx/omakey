package dev.omakey.app.keyboard

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.launch
import dev.omakey.app.BuildConfig
import dev.omakey.core.feedback.ActivePack
import dev.omakey.core.feedback.FeedbackEvent
import dev.omakey.core.feedback.FeedbackEvents
import dev.omakey.core.feedback.FeedbackTuning
import dev.omakey.core.feedback.HapticPrimitive
import dev.omakey.core.feedback.HapticRecipe
import dev.omakey.core.feedback.HapticSoundPreferences
import dev.omakey.core.feedback.HapticTier
import dev.omakey.core.feedback.SoundPack
import dev.omakey.core.feedback.SoundPacks
import dev.omakey.core.feedback.TakePicker

/** What the keyboard tells its feedback: which event happened. How that sounds (the chosen pack)
 * and feels (the motor's tier) is decided behind this interface, so call sites never name a
 * sample or a vibration. */
interface KeyboardFeedback {
    /** A key went down. [column]/[row] place it on the grid; Kalimba plays a note per position. */
    fun onKeyDown(code: Int, isCharacter: Boolean, column: Int = 0, row: Int = 0)

    /** A tapped key came up: a recorded board's quieter key-up sound, if the pack has one. */
    fun onKeyUp()

    /** Anything else: swipes, panels, toggles, cursor steps. [repeat] counts held repeats
     * (backspace, cursor steps), which only ever get lighter. */
    fun play(event: FeedbackEvent, repeat: Int = 0)
}

/**
 * The real engine.
 *
 * **Sound** is a pack of bundled samples played via SoundPool, rather than
 * AudioManager.playSoundEffect, which silently no-ops on many OEM builds when the phone's own
 * "Touch sounds" is off. The active pack and the shared interface family are loaded when the
 * keyboard starts (SoundPool loads asynchronously, and a sample loaded on first use is not ready
 * for that first play); a newly chosen pack loads in the background while the old one keeps
 * playing ([ActivePack]). [TakePicker] keeps consecutive presses from repeating. Clicks follow the
 * phone's silent and vibrate modes.
 *
 * **Haptics** use the best tier the motor supports ([HapticTier]); [FeedbackTuning] says what each
 * event feels like on it, and missing primitives fall back one at a time
 * ([FeedbackTuning.fallbackFor]), not the whole phone at once.
 */
class VibratorKeyboardFeedback(
    context: Context,
    private val preferences: HapticSoundPreferences,
    /** Load every pack up front: Settings' sound list, where tapping any sound plays it at once. */
    /** Settings: have every pack's preview keystroke ready, loaded once the first frame is up. */
    preloadPreviews: Boolean = false,
) : KeyboardFeedback {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)

    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    private val audioManager: AudioManager by lazy { appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    /** The motor's real tier, decided once — capabilities don't change at runtime. */
    private val deviceTier: HapticTier by lazy {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) -> HapticTier.RICH
            vibrator.hasAmplitudeControl() -> HapticTier.AMPLITUDE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> HapticTier.BASIC
            else -> HapticTier.AMPLITUDE
        }
    }

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val manifest: SoundManifest = runCatching {
        appContext.assets.open(SoundManifest.ASSET_PATH).bufferedReader().use { SoundManifest.parse(it.readText()) }
    }.getOrElse {
        Log.e(TAG, "no sound manifest", it)
        SoundManifest(emptyMap(), emptyMap())
    }

    // All touched on the main thread except readySampleIds (SoundPool's callback thread).
    private val sampleIds = HashMap<String, Int>()
    private val assetBySample = HashMap<Int, String>()
    private val readySampleIds: MutableSet<Int> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())
    private val picker = TakePicker()
    private val activePack: ActivePack
    private var requestedPack: String
    private var lastColumn = 0
    private var lastRow = 0

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                readySampleIds += sampleId
                main.post { onSampleReady() }
            }
        }
        requestedPack = currentPack().id
        activePack = ActivePack(requestedPack)
        load(requestedPack)
        // Only the one keystroke a preview plays, and not before Settings has drawn: loading every
        // take of every pack here (370 files, each opened on the main thread and decoded) held
        // Settings on a blank screen for 3-4 s (2026-12-04).
        if (preloadPreviews) {
            android.os.Looper.myQueue().addIdleHandler {
                manifest.packIds.forEach { loadAssets(manifest.previewAssets(it)) }
                false
            }
        }
        // Load a newly chosen pack the moment it's picked in Settings (the keyboard and Settings
        // share these preferences), not on the next keystroke, so typing never waits on it.
        scope.launch { preferences.settings.collect { switchIfChosen() } }
    }

    override fun onKeyDown(code: Int, isCharacter: Boolean, column: Int, row: Int) {
        lastColumn = column
        lastRow = row
        play(FeedbackEvents.forKeyDown(code, isCharacter))
    }

    override fun onKeyUp() {
        if (currentPack().hasRelease) play(FeedbackEvent.RELEASE)
    }

    override fun play(event: FeedbackEvent, repeat: Int) {
        val settings = preferences.settings.value
        val pack = switchIfChosen()
        if (settings.hapticEnabled) {
            val tier = settings.debugForceTier?.takeIf { BuildConfig.DEBUG } ?: deviceTier
            vibrate(FeedbackTuning.haptic(event, pack.haptic, tier, settings.hapticStrength, settings.soundEnabled, repeat), tier)
        }
        // Nothing while a newly chosen pack is still loading: never the previous pack's sound.
        val playing = activePack.playing
        if (settings.soundEnabled && playing != null) {
            playSound(playing, event, FeedbackTuning.soundVolume(event, settings.soundVolume, repeat), repeat)
        }
    }

    private fun switchIfChosen(): SoundPack {
        val pack = currentPack()
        if (pack.id != requestedPack) {
            requestedPack = pack.id
            activePack.request(pack.id)
            load(pack.id)
        }
        return pack
    }

    /** Packs whose audio is in this build, in shelf order. */
    /** One keystroke in [packId], whatever the current choice: what tapping a sound in Settings
     * plays. A single key, not a phrase: a 3-second preview on every tap was reported as annoying
     * (2026-12-03). */
    fun preview(packId: String) {
        val settings = preferences.settings.value
        val pack = SoundPacks.resolve(packId, manifest.packIds)
        loadAssets(manifest.previewAssets(pack.id))
        if (settings.hapticEnabled) {
            val tier = settings.debugForceTier?.takeIf { BuildConfig.DEBUG } ?: deviceTier
            vibrate(FeedbackTuning.haptic(FeedbackEvent.LETTER, pack.haptic, tier, settings.hapticStrength, settings.soundEnabled), tier)
        }
        if (settings.soundEnabled) {
            playSound(pack.id, FeedbackEvent.LETTER, FeedbackTuning.soundVolume(FeedbackEvent.LETTER, settings.soundVolume))
        }
    }

    fun availablePacks(): List<SoundPack> = SoundPacks.all.filter { it.id in manifest.packIds }

    private fun currentPack(): SoundPack = SoundPacks.resolve(preferences.settings.value.soundChoice, manifest.packIds)

    private fun load(packId: String) = loadAssets(manifest.allAssets(packId))

    private fun loadAssets(assets: Set<String>) {
        for (asset in assets) {
            if (asset in sampleIds) continue
            val id = runCatching {
                appContext.assets.openFd("${SoundManifest.ASSET_DIR}/$asset").use { soundPool.load(it, 1) }
            }.onFailure { Log.w(TAG, "can't load $asset", it) }.getOrNull() ?: continue
            sampleIds[asset] = id
            assetBySample[id] = asset
        }
        onSampleReady()
    }

    /** Marks every pack whose samples are all ready as loaded, so [ActivePack] can switch to it. */
    private fun onSampleReady() {
        for (id in manifest.packIds) {
            val assets = manifest.allAssets(id)
            if (assets.isNotEmpty() && assets.all { a -> sampleIds[a]?.let { it in readySampleIds } == true }) activePack.markLoaded(id)
        }
    }

    private fun playSound(packId: String, event: FeedbackEvent, volume: Float, repeat: Int = 0) {
        // Silent and vibrate modes mean "no noise from this phone"; a keyboard clicking anyway is
        // the thing people turn those modes on to stop.
        if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val takes = manifest.takes(packId, event)
        if (takes.isEmpty()) return
        val choice = if (packId == KALIMBA && event == FeedbackEvent.LETTER) {
            picker.kalimba(lastColumn, lastRow, takes.size)
        } else {
            picker.next(event, takes.size, repeat)
        }
        val sampleId = sampleIds[takes[choice.index]] ?: return
        if (sampleId !in readySampleIds) return
        val v = (volume * choice.gain).coerceIn(0f, 1f)
        soundPool.play(sampleId, v, v, if (event.isTyping) 2 else 1, 0, choice.rate)
    }

    // Each branch is reached only for the tier its Build.VERSION check (deviceTier) or the debug
    // override allows; the per-primitive support check below guards the newer ids. Lint can't
    // follow that.
    @android.annotation.SuppressLint("NewApi")
    private fun vibrate(recipe: HapticRecipe, tier: HapticTier) {
        runCatching {
            val effect = when (recipe) {
                HapticRecipe.None -> return
                is HapticRecipe.Composition -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
                    val c = VibrationEffect.startComposition()
                    for (step in recipe.steps) c.addPrimitive(supported(step.primitive), step.scale, step.delayMs)
                    c.compose()
                }
                is HapticRecipe.OneShot -> VibrationEffect.createOneShot(
                    recipe.durationMs,
                    if (vibrator.hasAmplitudeControl()) recipe.amplitude else VibrationEffect.DEFAULT_AMPLITUDE,
                )
                is HapticRecipe.Preset -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
                    VibrationEffect.createPredefined(
                        when {
                            recipe.heavy -> VibrationEffect.EFFECT_HEAVY_CLICK
                            recipe.tick -> VibrationEffect.EFFECT_TICK
                            else -> VibrationEffect.EFFECT_CLICK
                        },
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Not the default TOUCH usage: Android drops TOUCH vibrations when the phone's own
                // touch feedback is off, which silenced every keystroke on the developer's phone
                // (dumpsys vibrator_manager: "usage: TOUCH | ignored_for_settings", 2026-12-02).
                // A key press is hardware-like feedback, and omakey's own Vibration switch already
                // decides whether it plays.
                vibrator.vibrate(effect, hardwareFeedback())
            } else {
                vibrator.vibrate(effect)
            }
        }.onFailure { Log.w(TAG, "vibrate($tier) failed", it) }
    }

    private var hardwareFeedbackAttrs: Any? = null

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun hardwareFeedback(): android.os.VibrationAttributes =
        hardwareFeedbackAttrs as? android.os.VibrationAttributes
            ?: android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
                .also { hardwareFeedbackAttrs = it }

    private val primitiveSupport = HashMap<HapticPrimitive, Int>()

    /** The Android primitive id to play for [p]: itself if this motor has it, else the first
     * supported one down its fallback chain (which ends at CLICK, checked by the tier). */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun supported(p: HapticPrimitive): Int = primitiveSupport.getOrPut(p) {
        var cur: HapticPrimitive? = p
        while (cur != null) {
            val id = androidId(cur)
            if (id != null && vibrator.areAllPrimitivesSupported(id)) return@getOrPut id
            cur = FeedbackTuning.fallbackFor(cur)
        }
        VibrationEffect.Composition.PRIMITIVE_CLICK
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun androidId(p: HapticPrimitive): Int? = when (p) {
        HapticPrimitive.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
        HapticPrimitive.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
        HapticPrimitive.THUD -> VibrationEffect.Composition.PRIMITIVE_THUD
        HapticPrimitive.QUICK_RISE -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        HapticPrimitive.QUICK_FALL -> VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
        HapticPrimitive.LOW_TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else null
    }

    /** Frees the SoundPool's decoder and samples. Call when the owner (the keyboard service, the
     * Settings screen) is destroyed; this instance plays nothing afterwards. */
    fun release() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        main.removeCallbacksAndMessages(null)
        soundPool.release()
    }

    private companion object {
        const val TAG = "OmakeyFeedback"
        const val MAX_STREAMS = 8
        const val KALIMBA = "kalimba"

    }
}

/** No-op used wherever a KeyboardFeedback is required but there's nothing to hook up to — e.g.
 * the Settings screen's keyboard height preview, which isn't a real typing surface. */
object NoOpKeyboardFeedback : KeyboardFeedback {
    override fun onKeyDown(code: Int, isCharacter: Boolean, column: Int, row: Int) = Unit
    override fun onKeyUp() = Unit
    override fun play(event: FeedbackEvent, repeat: Int) = Unit
}
