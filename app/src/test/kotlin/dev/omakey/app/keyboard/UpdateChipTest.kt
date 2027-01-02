package dev.omakey.app.keyboard

import dev.omakey.app.keyboard.testing.KeyboardHarness
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The update chip: where it shows, what takes it away, and what it reports. When it is due is
 * `StoreUpdateNoticeTest` and `PackUpdatesTest`. */
class UpdateChipTest {
    private val board = KeyboardHarness()
    private val gone = mutableListOf<Pair<Long, Boolean>>()
    @After fun close() = board.close()

    private val shown get() = board.vm.uiState.value.updateOffer != null
    private fun offer() = board.vm.offerUpdate(UpdateOffer.LANGUAGE_PACK) { visibleMs, tapped -> gone += visibleMs to tapped }

    @Test fun `typing takes it away and says how long it was up`() {
        offer()
        assertTrue(shown)
        board.pause(5_000)
        assertTrue(shown)
        board.type("hi ")
        assertFalse(shown)
        assertEquals(1, gone.size)
        assertTrue(gone.single().first >= 5_000)
        assertFalse(gone.single().second)
        assertEquals("Hi |", board.withCursor)
    }

    @Test fun `a tap is reported once`() {
        offer()
        board.vm.dismissUpdate(tapped = true)
        board.vm.dismissUpdate()
        assertFalse(shown)
        assertEquals(listOf(true), gone.map { it.second })
    }

    @Test fun `gone in the next field`() {
        offer()
        board.openField("hello")
        assertFalse(shown)
    }

    @Test fun `never in a password field, and not counted as shown there`() {
        board.openField("", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        offer()
        assertFalse(shown)
        assertTrue(gone.isEmpty())
    }

    @Test fun `not over the lock screen, a copied clip or another bar page`() {
        board.vm.setDeviceLocked(true)
        offer(); assertFalse(shown)
        board.vm.setDeviceLocked(false)
        board.openBarPage(TopStripTab.TOOLS)
        offer(); assertFalse(shown)
        board.openBarPage(TopStripTab.SUGGESTIONS)
        board.vm.offerRecentClip("copied", board.nowMs)
        offer(); assertFalse(shown)
        assertTrue(gone.isEmpty())
    }

    @Test fun `an app update takes the place of a pack's, which was hardly seen`() {
        offer()
        board.vm.offerUpdate(UpdateOffer.APP) { _, _ -> }
        assertEquals(UpdateOffer.APP, board.vm.uiState.value.updateOffer)
        assertEquals(1, gone.size)
        assertFalse(gone.single().second)
    }

    @Test fun `Settings names the languages`() {
        assertEquals(null, dev.omakey.app.settings.packUpdateSummary(emptyList()))
        assertEquals("Update ready for Russian", dev.omakey.app.settings.packUpdateSummary(listOf("Russian")))
        assertEquals("Updates ready for Russian and French", dev.omakey.app.settings.packUpdateSummary(listOf("Russian", "French")))
        assertEquals("3 updates ready", dev.omakey.app.settings.packUpdateSummary(listOf("Russian", "French", "Polish")))
        assertEquals(dev.omakey.app.settings.SettingsTarget.Page(dev.omakey.app.settings.SettingsPage.LANGUAGES), dev.omakey.app.settings.settingsTarget("page:LANGUAGES"))
    }
}
