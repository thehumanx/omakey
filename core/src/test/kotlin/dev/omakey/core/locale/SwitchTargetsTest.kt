package dev.omakey.core.locale

import dev.omakey.core.layout.EnglishLayouts
import org.junit.Assert.assertEquals
import org.junit.Test

class SwitchTargetsTest {
    private val english = KeyboardLocale.EnUs

    @Test
    fun `english alone with only qwerty has nothing to switch`() =
        assertEquals(1, listOf(english.withoutLayouts(english.layoutsOffByDefault)).switchTargets())

    @Test
    fun `english alone with dvorak turned on has two places to switch between`() {
        val withDvorak = english.withoutLayouts(english.layoutsOffByDefault - EnglishLayouts.Dvorak.id)
        assertEquals(2, listOf(withDvorak).switchTargets())
    }

    @Test
    fun `every layout of every language counts`() {
        val spanish = english.copy(id = "es_ES", letterLayoutChoices = emptyList())
        assertEquals(7, listOf(english, spanish).switchTargets())
    }
}
