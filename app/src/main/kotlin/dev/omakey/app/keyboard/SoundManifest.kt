package dev.omakey.app.keyboard

import dev.omakey.core.feedback.FeedbackEvent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What `assets/sounds/manifest.json` (written by `scripts/build_sounds.py`) says is on disk: per
 * pack, the asset paths of each event's takes, plus the shared interface family.
 *
 * Lookup falls back so a pack never has to define everything: an interface event a pack doesn't
 * voice comes from the family, and a keystroke it doesn't voice plays its letter sound. A release
 * never falls back: only packs that recorded one play it.
 */
data class SoundManifest(
    val packs: Map<String, Map<FeedbackEvent, List<String>>>,
    val interfaceFamily: Map<FeedbackEvent, List<String>>,
) {
    val packIds: Set<String> get() = packs.keys

    fun takes(packId: String, event: FeedbackEvent): List<String> {
        val pack = packs[packId] ?: return emptyList()
        pack[event]?.let { return it }
        return when {
            event == FeedbackEvent.RELEASE -> emptyList()
            !event.isTyping -> interfaceFamily[event].orEmpty()
            else -> pack[FeedbackEvent.LETTER].orEmpty()
        }
    }

    /** What a Settings preview plays — one keystroke — so all it needs loaded. */
    fun previewAssets(packId: String): Set<String> = takes(packId, FeedbackEvent.LETTER).toSet()

    /** Every asset a pack can play, family included: what to load before it's ready. */
    fun allAssets(packId: String): Set<String> =
        (packs[packId].orEmpty().values.flatten() + interfaceFamily.values.flatten()).toSet()

    companion object {
        const val ASSET_DIR = "sounds"
        const val ASSET_PATH = "$ASSET_DIR/manifest.json"

        // Invariant 6: newer builders may add fields an older app doesn't know.
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): SoundManifest {
            val raw = json.decodeFromString(Raw.serializer(), text)
            fun events(m: Map<String, List<String>>) =
                m.mapNotNull { (k, v) -> FeedbackEvent.fromManifestKey(k)?.let { it to v } }.toMap()
            return SoundManifest(
                packs = raw.packs.associate { it.id to events(it.takes) },
                interfaceFamily = events(raw.interfaceFamily),
            )
        }
    }

    @Serializable
    private data class Raw(
        val packs: List<RawPack> = emptyList(),
        @SerialName("interface") val interfaceFamily: Map<String, List<String>> = emptyMap(),
    )

    @Serializable
    private data class RawPack(val id: String, val takes: Map<String, List<String>> = emptyMap())
}
