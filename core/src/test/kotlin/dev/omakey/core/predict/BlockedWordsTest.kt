package dev.omakey.core.predict

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedWordsTest {
    private val blocked = BlockedWords(mapOf("en_US" to setOf("ducking"), "es_ES" to setOf("casa")))

    @Test
    fun `a blocked word is blocked whatever its capitals, in its own language only`() {
        assertTrue(blocked.isBlocked("en_US", "ducking"))
        assertTrue(blocked.isBlocked("en_US", "Ducking"))
        assertFalse(blocked.isBlocked("es_ES", "ducking"))
        assertFalse(blocked.isBlocked("en_US", "casa"))
        assertFalse(blocked.isBlocked("fr_FR", "ducking"))
    }

    @Test
    fun `a turkish word is blocked whichever i it is typed with`() {
        val turkish = BlockedWords(mapOf("tr_TR" to setOf("iyi", "ılık")))
        assertTrue(turkish.isBlocked("tr_TR", "İYİ"))
        assertTrue(turkish.isBlocked("tr_TR", "ILIK"))
    }
}
