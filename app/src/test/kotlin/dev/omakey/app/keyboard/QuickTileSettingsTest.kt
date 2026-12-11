package dev.omakey.app.keyboard

import dev.omakey.app.settings.SettingKey
import dev.omakey.app.settings.SettingsPage
import dev.omakey.app.settings.SettingsTarget
import dev.omakey.app.settings.settingsTarget
import dev.omakey.core.layout.QuickTileId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class QuickTileSettingsTest {
    @Test
    fun `every tile's long-press target is a real setting or page`() {
        QuickTileId.entries.forEach { id ->
            val target = quickTileSetting(id) ?: return@forEach
            assertNotNull("$id → $target doesn't exist", settingsTarget(target))
        }
    }

    @Test
    fun `language goes to Languages, theme to the Theme page, and Settings has nothing more`() {
        assertEquals(SettingsTarget.Key(SettingKey.LANGUAGES), settingsTarget(quickTileSetting(QuickTileId.LANGUAGE)))
        assertEquals(SettingsTarget.Page(SettingsPage.THEME), settingsTarget(quickTileSetting(QuickTileId.THEME)))
        assertNull(quickTileSetting(QuickTileId.SETTINGS))
    }

    @Test
    fun `anything unknown opens Settings as usual`() {
        assertNull(settingsTarget(null))
        assertNull(settingsTarget("key:NOPE"))
        assertNull(settingsTarget("THEME"))
        assertNull(settingsTarget("file:THEME"))
    }
}
