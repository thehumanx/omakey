package dev.omakey.core.pack

import dev.omakey.core.locale.Casing
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSpecTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `never-produce words are kept in the language's lookup form`() {
        val spec = json.decodeFromString(ProfileSpec.serializer(), """{"script":"LATIN","hasCase":true,"neverProduce":["Siktir","SIKI"]}""")
        assertEquals(setOf("siktir", "sıkı"), spec.toProfile(Casing.TURKIC).neverProduce)
    }

    @Test
    fun `a profile without the list has none`() {
        val spec = json.decodeFromString(ProfileSpec.serializer(), """{"script":"LATIN","hasCase":true}""")
        assertTrue(spec.toProfile().neverProduce.isEmpty())
    }
}
