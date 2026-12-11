package dev.omakey.core.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerAppSettingsTest {
    private val enabled = listOf("en_US", "ne_NP")

    @Test
    fun `typing in an app lists it as seen, never as a rule`() {
        val s = PerAppSettings().withSeen("chat", "Chat", now = 5)
        assertEquals(listOf(SeenApp("chat", "Chat", 5)), s.seen)
        assertTrue(s.rules.isEmpty())
    }

    @Test
    fun `seen apps keep the newest first, a blank label keeps the old one, and the oldest drop off`() {
        var s = PerAppSettings().withSeen("a", "A", 1).withSeen("b", "B", 2).withSeen("a", "", 3)
        assertEquals(listOf("a", "b"), s.seen.map { it.packageName })
        assertEquals("A", s.seen.first().label)
        repeat(PerAppSettings.MAX_SEEN + 5) { s = s.withSeen("app$it", "", it.toLong()) }
        assertEquals(PerAppSettings.MAX_SEEN, s.seen.size)
    }

    @Test
    fun `a rule is added once and changed in place`() {
        val s = PerAppSettings().withRule("bank", "Bank").withRule("bank") { it.copy(incognito = true) }
        assertEquals(listOf(AppRule("bank", "Bank", incognito = true)), s.rules)
    }

    @Test
    fun `a rule that changes nothing is empty`() {
        assertTrue(AppRule("x").isEmpty)
        assertTrue(!AppRule("x", language = "ne_NP").isEmpty)
    }

    @Test
    fun `the field's language wins, then the app's fixed one, then the one last used there`() {
        val s = PerAppSettings()
            .withSeen("chat", "", 1).withLastLanguage("chat", "ne_NP")
            .withSeen("work", "", 2).withLastLanguage("work", "ne_NP")
            .withRule("work") { it.copy(language = "en_US") }
        assertEquals("en_US", s.languageFor("chat", hinted = "en_US", enabledIds = enabled))
        assertEquals("ne_NP", s.languageFor("chat", hinted = null, enabledIds = enabled))
        assertEquals("en_US", s.languageFor("work", hinted = null, enabledIds = enabled))
        assertNull(s.languageFor("other", hinted = null, enabledIds = enabled))
    }

    @Test
    fun `forgetting remembered languages keeps the apps and their rules`() {
        val s = PerAppSettings().withSeen("chat", "Chat", 1).withLastLanguage("chat", "ne_NP")
            .withRule("work") { it.copy(language = "en_US") }
        assertEquals(1, s.rememberedCount)
        val forgot = s.withoutRememberedLanguages()
        assertEquals(0, forgot.rememberedCount)
        assertEquals(listOf("chat"), forgot.seen.map { it.packageName })
        assertEquals("en_US", forgot.languageFor("work", null, enabled))
    }

    @Test
    fun `a remembered language is ignored when remembering is off or it's no longer enabled`() {
        val s = PerAppSettings().withSeen("chat", "", 1).withLastLanguage("chat", "ne_NP")
        assertNull(s.copy(rememberLanguage = false).languageFor("chat", null, enabled))
        assertNull(s.languageFor("chat", null, listOf("en_US")))
    }
}
