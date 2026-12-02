package dev.omakey.core.feedback

/** How a pack's keystrokes feel, rendered by [FeedbackTuning.haptic] as well as each motor can.
 * [DEFAULT_CLICK] is the tuned click omakey always had; it is what everyone feels with sound off. */
enum class HapticCharacter { DEFAULT_CLICK, SOFT_LOW, SOFT, SHARP, DOUBLE, HEAVY, QUICK, LIGHTEST }

enum class PackGroup { KEYBOARDS, FUN }

data class SoundPack(
    val id: String,
    val displayName: String,
    val group: PackGroup,
    val haptic: HapticCharacter,
    /** Recorded boards have a quieter key-up sound; played on lift for a tap. */
    val hasRelease: Boolean,
    /** One line under the name on the shelf (approved in the shelf mock, 2026-12-02). */
    val blurb: String = "",
)

/**
 * The shelf. Its order is the order Settings shows. Audio for each id is in
 * `assets/sounds/<id>/` when built; a pack the build skipped (its recordings not chosen yet) is
 * resolved past by [resolve], so a stored choice never plays silence.
 *
 * Ids stored by older versions are mapped at read time, not rewritten, so a downgrade still
 * finds the id it knows.
 */
object SoundPacks {
    val all: List<SoundPack> = listOf(
        // The original clicks, back under their own ids (developer, 2026-12-02, after the
        // synthesized boards were rejected): real recordings, re-cut by scripts/build_sounds.py.
        SoundPack(SoundChoices.DEEP, "Deep", PackGroup.KEYBOARDS, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "Full and rounded"),
        SoundPack(SoundChoices.CRISP, "Crisp", PackGroup.KEYBOARDS, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "Bright and snappy"),
        SoundPack(SoundChoices.SOFT, "Soft", PackGroup.KEYBOARDS, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "Quiet and muted"),
        SoundPack(SoundChoices.CLASSIC, "Classic", PackGroup.KEYBOARDS, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "The first omakey click"),
        SoundPack("kalimba", "Kalimba", PackGroup.FUN, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "Every key a note"),
        SoundPack("bubble", "Bubble", PackGroup.FUN, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "Soft pops"),
        SoundPack("pencil", "Pencil", PackGroup.FUN, HapticCharacter.DEFAULT_CLICK, hasRelease = false, blurb = "Nearly silent"),
    )

    const val DEFAULT = SoundChoices.DEEP

    // Ids only the 2026-12-02 test build of the synthesized boards stored; unknown ones (retro…)
    // fall to DEFAULT.
    private val legacy = mapOf(
        "thock" to SoundChoices.DEEP,
        "creamy" to SoundChoices.SOFT,
        "clack" to SoundChoices.CRISP,
    )

    private val byIdMap = all.associateBy { it.id }

    /** The pack for a stored id: legacy ids mapped, unknown ids to [DEFAULT]. */
    fun byId(id: String): SoundPack = byIdMap[legacy[id] ?: id] ?: byIdMap.getValue(DEFAULT)

    /** [byId], limited to packs whose audio is present: a missing pack falls to the first present
     * Keyboards pack, else the first present pack, in shelf order. */
    fun resolve(id: String, available: Set<String>): SoundPack {
        val wanted = byId(id)
        if (wanted.id in available) return wanted
        val present = all.filter { it.id in available }
        return present.firstOrNull { it.group == PackGroup.KEYBOARDS } ?: present.firstOrNull() ?: wanted
    }
}
