package dev.omakey.core.edit

import dev.omakey.core.edit.TextStyling.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextStylingTest {
    private val whatsapp = TextStyling.markupFor("com.whatsapp")
    private val discord = TextStyling.markupFor("com.discord")

    @Test
    fun `whatsapp gets its own markers, hugging the words`() {
        assertEquals("*hello there*", TextStyling.apply("hello there", Style.BOLD, whatsapp))
        assertEquals(" _hi_ ", TextStyling.apply(" hi ", Style.ITALIC, whatsapp))
        assertEquals("~gone~", TextStyling.apply("gone", Style.STRIKETHROUGH, whatsapp))
        assertEquals("*one*\n\n*two*", TextStyling.apply("one\n\ntwo", Style.BOLD, whatsapp))
    }

    @Test
    fun `a second tap takes markup off`() {
        assertEquals("hello", TextStyling.apply("*hello*", Style.BOLD, whatsapp))
        assertEquals("hello", TextStyling.apply("**hello**", Style.BOLD, discord))
        // Discord's italic marker is bold's half: bold text is wrapped again, not unwrapped.
        assertEquals("*hi*", TextStyling.apply("hi", Style.ITALIC, discord))
        assertEquals("***hi***", TextStyling.apply("**hi**", Style.ITALIC, discord))
        assertEquals("**hi**", TextStyling.apply("***hi***", Style.ITALIC, discord))
        assertEquals("hi", TextStyling.apply("*hi*", Style.ITALIC, discord))
    }

    @Test
    fun `apps without markup get Unicode letters`() {
        assertNull(TextStyling.markupFor("com.instagram.android"))
        assertEquals("𝗛𝗶 𝟮", TextStyling.apply("Hi 2", Style.BOLD, null))
        assertEquals("𝘏𝘪 2", TextStyling.apply("Hi 2", Style.ITALIC, null))
    }

    @Test
    fun `bold and italic combine and come off one at a time`() {
        val both = TextStyling.apply(TextStyling.apply("ok", Style.BOLD, null), Style.ITALIC, null)
        assertEquals("𝙤𝙠", both)
        assertEquals("𝘰𝘬", TextStyling.apply(both, Style.BOLD, null))
        assertEquals("ok", TextStyling.apply("𝗼𝗸", Style.BOLD, null))
    }

    @Test
    fun `letters without a styled form stay plain`() {
        assertEquals("𝗭𝗮ż𝗼𝗹ć", TextStyling.apply("Zażolć", Style.BOLD, null))
        assertEquals("ß", TextStyling.apply("ß", Style.BOLD, null))
    }

    @Test
    fun `strikethrough marks every visible character and toggles`() {
        val struck = TextStyling.apply("ab c", Style.STRIKETHROUGH, null)
        assertEquals("a̶b̶ c̶", struck)
        assertEquals("ab c", TextStyling.apply(struck, Style.STRIKETHROUGH, null))
        assertEquals("ż̶", TextStyling.apply("ż", Style.STRIKETHROUGH, null))
        assertEquals("𝗮̶", TextStyling.apply("𝗮", Style.STRIKETHROUGH, null))
    }
}
