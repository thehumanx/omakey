package dev.omakey.app.settings

import dev.omakey.core.backup.BackupPart
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupHeadsUpTest {

    @Test
    fun `names what stays and what is removed`() = assertEquals(
        "These replace what this keyboard has now for the parts ticked. Clipboard history stays as it is. " +
            "German will be removed. What's replaced can't be brought back.",
        headsUp(setOf(BackupPart.CLIPBOARD), listOf("German"), hasOwnData = true),
    )

    @Test
    fun `several kept parts read as a list`() = assertEquals(
        "These replace what this keyboard has now for the parts ticked. Settings, Snippets stay as they are. " +
            "What's replaced can't be brought back.",
        headsUp(setOf(BackupPart.SNIPPETS, BackupPart.SETTINGS), emptyList(), hasOwnData = true),
    )

    @Test
    fun `a fresh keyboard isn't told what stays`() = assertEquals(
        "These replace what this keyboard has now for the parts ticked. What's replaced can't be brought back.",
        headsUp(setOf(BackupPart.CLIPBOARD), emptyList(), hasOwnData = false),
    )
}
