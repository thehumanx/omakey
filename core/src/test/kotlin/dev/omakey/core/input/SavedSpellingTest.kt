package dev.omakey.core.input

import dev.omakey.core.input.AutoCapitalization.FieldMode
import dev.omakey.core.locale.LanguageProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedSpellingTest {

    private fun saved(word: String, before: String, autoCapitalize: Boolean = true, known: Boolean = true) =
        SavedSpelling.of(word, before, LanguageProfile.English, FieldMode.SENTENCES, autoCapitalize, known)

    @Test
    fun `a new word saved at a sentence start keeps its capital`() {
        // The report: a name typed after a full stop, auto-capitalised, saved in small letters.
        assertEquals("Bibek", saved("Bibek", "I went home. Bibek ", known = false))
        assertEquals("Bibek", saved("Bibek", "Bibek", known = false))
    }

    @Test
    fun `a capital the keyboard added at a sentence start is not saved`() {
        assertEquals("hello", saved("Hello", "Hello"))
        assertEquals("hello", saved("Hello", "I went home. Hello "))
    }

    @Test
    fun `a capital typed mid-sentence is kept`() {
        assertEquals("Bibek", saved("Bibek", "I met Bibek"))
    }

    @Test
    fun `inner capitals are always kept`() {
        assertEquals("iPhone", saved("iPhone", "iPhone"))
        assertEquals("McDonald", saved("McDonald", "McDonald"))
        assertEquals("BIBEK", saved("BIBEK", "BIBEK"))
    }

    @Test
    fun `with auto-capitalise off every capital is the user's`() {
        assertEquals("Bibek", saved("Bibek", "Bibek", autoCapitalize = false))
    }

    @Test
    fun `a word that can't be found in the text is kept as written`() {
        assertEquals("Bibek", saved("Bibek", ""))
        assertEquals("Bibek", saved("Bibek", "something else"))
    }

    @Test
    fun `a turkish sentence-start capital is saved in turkish lower case`() {
        val turkish = dev.omakey.core.locale.LanguageProfile.English.withOrthography(emptyList(), emptySet()).let { dev.omakey.core.locale.LanguageProfile(script = it.script, hasCase = true, capitalizeAfter = it.capitalizeAfter, doubleSpaceInserts = it.doubleSpaceInserts, punctuationCycle = it.punctuationCycle, casing = dev.omakey.core.locale.Casing.TURKIC) }
        assertEquals("ılık", SavedSpelling.of("Ilık", "Ilık", turkish, FieldMode.SENTENCES, autoCapitalizeEnabled = true))
    }
}
