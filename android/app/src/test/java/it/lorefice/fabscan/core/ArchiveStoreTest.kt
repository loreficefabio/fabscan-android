package it.lorefice.fabscan.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

class ArchiveStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_000L
    private lateinit var store: ArchiveStore

    @Before
    fun setUp() {
        store = ArchiveStore(tmp.root) { now }
    }

    private fun image(vararg bytes: Byte): File = tmp.newFile().apply { writeBytes(bytes) }

    @Test
    fun createThenGetReturnsSameDocumentWithCopiedFiles() {
        val content = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        val src = image(*content)
        val doc = store.create(listOf(src), "Documento")

        val loaded = store.get(doc.id)
        assertEquals(doc, loaded)
        requireNotNull(loaded)
        assertEquals(1, loaded.pages.size)
        assertEquals(now, loaded.createdAt)
        assertEquals(now, loaded.updatedAt)

        val page = loaded.pages[0]
        val file = store.pageFile(loaded, page)
        assertTrue(file.exists())
        assertEquals(File(File(tmp.root, doc.id), "pages"), file.parentFile)
        assertEquals("${page.id}.jpg", file.name)
        assertArrayEquals(content, file.readBytes())
    }

    @Test
    fun listOrdersByUpdatedAtDescending() {
        now = 1_000L
        val older = store.create(listOf(image(1)), "Vecchio")
        now = 2_000L
        val newer = store.create(listOf(image(2)), "Nuovo")

        val list = store.list()
        assertEquals(listOf(newer.id, older.id), list.map { it.id })
    }

    @Test
    fun saveUpdatesTimestampAndIsRereadByGet() {
        val doc = store.create(listOf(image(1)), "Originale")
        now += 5_000L

        val saved = store.save(doc.copy(name = "Rinominato"))
        assertEquals(now, saved.updatedAt)
        assertEquals(doc.createdAt, saved.createdAt)

        val reread = store.get(doc.id)
        requireNotNull(reread)
        assertEquals("Rinominato", reread.name)
        assertEquals(now, reread.updatedAt)
    }

    @Test
    fun addPagesAppendsAndRemovePageDeletesFile() {
        val doc = store.create(listOf(image(1)), "Documento")
        val added = store.addPages(doc.id, listOf(image(2), image(3)))
        assertEquals(3, added.pages.size)
        assertEquals(doc.pages[0].id, added.pages[0].id)

        val removedPage = added.pages[0]
        val removedFile = store.pageFile(added, removedPage)
        assertTrue(removedFile.exists())

        val after = store.removePage(doc.id, removedPage.id)
        assertEquals(2, after.pages.size)
        assertFalse(after.pages.any { it.id == removedPage.id })
        assertFalse(removedFile.exists())
        assertTrue(store.pageFile(after, after.pages[0]).exists())
    }

    @Test
    fun deleteRemovesFolderAndGetReturnsNull() {
        val doc = store.create(listOf(image(1)), "Documento")
        assertTrue(File(tmp.root, doc.id).exists())

        store.delete(doc.id)

        assertNull(store.get(doc.id))
        assertFalse(File(tmp.root, doc.id).exists())
    }

    @Test
    fun listSkipsFolderWithCorruptDocJson() {
        val good = store.create(listOf(image(1)), "Buono")
        File(tmp.root, "rotto").mkdirs()
        File(tmp.root, "rotto/doc.json").writeText("{ questo non è json valido")

        val list = store.list()
        assertEquals(listOf(good.id), list.map { it.id })
    }

    @Test
    fun leftoverTmpFileDoesNotBreakGet() {
        val doc = store.create(listOf(image(1)), "Documento")
        File(tmp.root, "${doc.id}/doc.json.tmp").writeText("spazzatura")

        assertEquals(doc, store.get(doc.id))
    }

    @Test
    fun defaultNameFormatsLocalDateTime() {
        val zone = ZoneId.of("Europe/Rome")
        val epochMs = ZonedDateTime.of(2026, 11, 28, 14, 5, 0, 0, zone)
            .toInstant()
            .toEpochMilli()

        assertEquals("Scansione 2026-11-28 14.05", defaultName(epochMs, zone))
    }
}
