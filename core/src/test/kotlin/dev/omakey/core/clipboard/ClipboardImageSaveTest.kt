package dev.omakey.core.clipboard

import android.content.Context
import android.content.ContextWrapper
import dev.omakey.core.db.ClipboardDao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import java.lang.reflect.Proxy

/** A copied image belongs to another app, which can take it away: that must cost the history entry,
 * never the keyboard. It used to crash each time the keyboard opened (2026-12-22). */
class ClipboardImageSaveTest {
    @get:Rule val folder = TemporaryFolder()

    private val store by lazy {
        val context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = folder.root
        }
        val dao = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ClipboardDao::class.java)) { _, _, _ -> null } as ClipboardDao
        ClipboardHistoryStore(context, dao)
    }

    @Test
    fun `an image omakey may no longer read is left out`() {
        assertNull(store.saveImage { throw SecurityException("no access") })
    }

    @Test
    fun `an image that is gone is left out`() {
        assertNull(store.saveImage { throw FileNotFoundException() })
        assertNull(store.saveImage { null })
    }

    @Test
    fun `a readable image is saved`() {
        val path = store.saveImage { byteArrayOf(1, 2, 3).inputStream() }
        assertEquals(3L, File(path!!).length())
    }
}
