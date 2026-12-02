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
        SoundPack("thock", "Thock", PackGroup.KEYBOARDS, HapticCharacter.SOFT_LOW, hasRelease = true, blurb = "Deep and muffled"),
        SoundPack("creamy", "Creamy", PackGroup.KEYBOARDS, HapticCharacter.SOFT, hasRelease = true, blurb = "Smooth and soft"),
        SoundPack("clack", "Clack", PackGroup.KEYBOARDS, HapticCharacter.SHARP, hasRelease = true, blurb = "Bright and crisp"),
        SoundPack("clicky", "Clicky", PackGroup.KEYBOARDS, HapticCharacter.DOUBLE, hasRelease = true, blurb = "A tactile click"),
        SoundPack("typewriter", "Typewriter", PackGroup.KEYBOARDS, HapticCharacter.HEAVY, hasRelease = true, blurb = "Vintage, with a bell"),
        SoundPack("kalimba", "Kalimba", PackGroup.FUN, HapticCharacter.SOFT, hasRelease = false, blurb = "Every key a note"),
        SoundPack("raindrop", "Raindrop", PackGroup.FUN, HapticCharacter.LIGHTEST, hasRelease = false, blurb = "Drops on glass"),
        SoundPack("bubble", "Bubble", PackGroup.FUN, HapticCharacter.QUICK, hasRelease = false, blurb = "Soft pops"),
        SoundPack("retro", "Retro", PackGroup.FUN, HapticCharacter.SHARP, hasRelease = false, blurb = "8-bit blips"),
        SoundPack("pencil", "Pencil", PackGroup.FUN, HapticCharacter.LIGHTEST, hasRelease = false, blurb = "Nearly silent"),
    )

    const val DEFAULT = "thock"

    private val legacy = mapOf(
        "click_crisp" to "clack",
        "click_deep" to "thock",
        "click_soft" to "creamy",
        "click_classic" to "clack",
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
