package dev.omakey.core.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChangelogTest {

    private val sample = """
        # Changelog

        All notable changes to omakey are documented here.

        ## [Unreleased]

        ### Added
        - **New themes.** Six paintings and
          eight gradients.

        ## [6.1.0] — 2026-12-01

        Emoji search and a round of fixes.

        ### Added
        - **Search emoji.** Tap the magnifier.
        - Grab the APK from GitHub Releases.

        ### Fixed
        - **Sideload installs** update in place.
        - **Recent emoji stay put.**
    """.trimIndent()

    @Test fun `releases in order, unreleased first, with sections and joined bullets`() {
        val releases = Changelog.parse(sample)
        assertEquals(listOf(null, "6.1.0"), releases.map { it.version })
        assertEquals(listOf(null, "2026-12-01"), releases.map { it.date })
        assertEquals("Emoji search and a round of fixes.", releases[1].summary)
        assertEquals(listOf("Added"), releases[0].sections.map { it.title })
        assertEquals("**New themes.** Six paintings and eight gradients.", releases[0].sections[0].items.single())
        assertEquals(listOf("Added", "Fixed"), releases[1].sections.map { it.title })
        assertEquals(2, releases[1].sections[1].items.size)
    }

    @Test fun `the store build leaves out GitHub, APK and sideload lines, and empty sections`() {
        val store = Changelog.parse(sample).map { it.forStore() }
        val added = store[1].sections.first { it.title == "Added" }.items
        assertEquals(listOf("**Search emoji.** Tap the magnifier."), added)
        assertEquals(listOf("**Recent emoji stay put.**"), store[1].sections.first { it.title == "Fixed" }.items)
        val noneLeft = Release(version = "1.0", date = null, summary = "Get the APK on GitHub.", sections = listOf(Section("Added", listOf("Sideload it."))))
        assertNull(noneLeft.forStore().summary)
        assertTrue(noneLeft.forStore().sections.isEmpty())
    }

    @Test fun `a headline for the What's new row`() {
        val releases = Changelog.parse(sample)
        assertEquals("New themes", releases[0].headline())
        assertEquals("Search emoji, Recent emoji stay put", Changelog.parse(sample)[1].forStore().headline())
    }

    @Test fun `the real changelog parses into releases with content`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val releases = Changelog.parse(File(root, "CHANGELOG.md").readText())
        assertTrue(releases.size > 10)
        // Unreleased is empty right after a release, and the app leaves it out then.
        assertTrue(releases.filter { it.version != null }.all { r -> r.sections.isNotEmpty() || r.summary != null })
        assertTrue(releases.drop(1).all { it.version != null })
    }
}
