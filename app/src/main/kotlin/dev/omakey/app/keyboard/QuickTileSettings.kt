package dev.omakey.app.keyboard

import dev.omakey.core.layout.QuickTileId

/**
 * Where long-pressing a Quick access tile goes in Settings: the setting behind it, as
 * `key:<SettingKey>` (opens its page and highlights the row) or `page:<SettingsPage>` (a whole
 * page, for a tile that is the page: Theme). Null for a tile with nothing more to set (Settings
 * itself, Compact). `QuickTileSettingsTest` checks every target still exists.
 */
internal fun quickTileSetting(id: QuickTileId): String? = when (id) {
    QuickTileId.INCOGNITO -> "key:LEARN_FROM_TYPING"
    QuickTileId.ONE_HANDED, QuickTileId.FLOATING, QuickTileId.RESIZE -> "key:SIZE_POSITION"
    QuickTileId.GRID -> "key:LAYOUT_STYLE"
    QuickTileId.SPLIT -> "key:SPLIT_DUPLICATE_KEYS"
    QuickTileId.THEME, QuickTileId.LIGHT_DARK -> "page:THEME"
    QuickTileId.LANGUAGE -> "key:LANGUAGES"
    QuickTileId.AUTOCORRECT -> "key:AUTOCORRECT"
    QuickTileId.CLIPBOARD -> "page:CLIPBOARD"
    QuickTileId.EMOJI -> "key:EMOJI_SKIN_TONE"
    QuickTileId.WORD_CHOICES -> "key:CANDIDATES_ON_KEYS"
    QuickTileId.NUMBER_ROW -> "key:NUMBER_ROW"
    QuickTileId.SETTINGS, QuickTileId.COMPACT, QuickTileId.VOICE -> null
}
