package dev.omakey.core.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class WholeWordFitTest {
    @Test fun `everything that fits is shown`() = assertEquals(3, WholeWordFit.count(listOf(30f, 30f, 30f), 100f, 5f))

    @Test fun `gaps count`() = assertEquals(2, WholeWordFit.count(listOf(30f, 30f, 30f), 90f, 5f))

    @Test fun `an item that does not fit stops the row, keeping rank order`() =
        assertEquals(1, WholeWordFit.count(listOf(40f, 80f, 10f), 100f, 5f))

    @Test fun `exactly full fits`() = assertEquals(2, WholeWordFit.count(listOf(50f, 45f), 100f, 5f))

    @Test fun `nothing fits in no room`() = assertEquals(0, WholeWordFit.count(listOf(10f), 5f, 0f))

    @Test fun `empty is zero`() = assertEquals(0, WholeWordFit.count(emptyList(), 100f, 5f))

    @Test fun `a word that fits is left alone`() = assertEquals("okay", WholeWordFit.cutMiddle("okay") { it.length <= 6 })

    @Test fun `a long word loses its middle, keeping both ends`() =
        assertEquals("unfo…tely", WholeWordFit.cutMiddle("unfortunately") { it.length <= 9 })

    @Test fun `quotes survive the cut`() =
        assertEquals("“unf…ely”", WholeWordFit.cutMiddle("“unfortunately”") { it.length <= 9 })

    @Test fun `never shorter than one letter each side`() =
        assertEquals("u…y", WholeWordFit.cutMiddle("unfortunately") { false })
}
