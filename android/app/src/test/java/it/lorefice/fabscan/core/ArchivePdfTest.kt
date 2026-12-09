package it.lorefice.fabscan.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchivePdfTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_000L
    private lateinit var store: ArchiveStore

    @Before
    fun setUp() {
        store = ArchiveStore(tmp.root) { now }
    }

    private fun pdf(vararg bytes: Byte): File = tmp.newFile().apply { writeBytes(bytes) }

    @Test
    fun createPdfRoundTripKeepsKindPageCountAndIdenticalFile() {
        val content = byteArrayOf(0x25, 0x50, 0x44, 0x46, 1, 2, 3, 4, 5)
        val src = pdf(*content)

        val doc = store.createPdf(src, "Bolletta", 3)

        assertEquals(DocKind.PDF, doc.kind)
        assertEquals(3, doc.pageCount)
        assertTrue(doc.pages.isEmpty())
        assertEquals(now, doc.createdAt)
        assertEquals(now, doc.updatedAt)

        val loaded = store.get(doc.id)
        assertEquals(doc, loaded)
        requireNotNull(loaded)
        assertEquals(DocKind.PDF, loaded.kind)
        assertEquals(3, loaded.pageCount)

        val copied = store.pdfFile(loaded)
        assertEquals(File(File(tmp.root, doc.id), "source.pdf"), copied)
        assertTrue(copied.exists())
        assertArrayEquals(content, copied.readBytes())
    }

    @Test
    fun listMixesScanAndPdfOrderedByUpdatedAt() {
        now = 1_000L
        val scanOld = store.create(listOf(pdf(1)), "Scansione vecchia")
        now = 2_000L
        val pdfDoc = store.createPdf(pdf(2), "PDF", 2)
        now = 3_000L
        val scanNew = store.create(listOf(pdf(3)), "Scansione nuova")

        val list = store.list()
        assertEquals(listOf(scanNew.id, pdfDoc.id, scanOld.id), list.map { it.id })
        assertEquals(listOf(DocKind.SCAN, DocKind.PDF, DocKind.SCAN), list.map { it.kind })
    }

    @Test
    fun legacyDocJsonWithoutKindReadsAsScan() {
        val dir = File(tmp.root, "vecchio").apply { mkdirs() }
        File(dir, "doc.json").writeText(
            """{"id":"vecchio","name":"Documento vecchio","createdAt":10,"updatedAt":20,"pages":[]}"""
        )

        val doc = store.get("vecchio")
        requireNotNull(doc)
        assertEquals(DocKind.SCAN, doc.kind)
        assertEquals(0, doc.pageCount)
        assertEquals("Documento vecchio", doc.name)
    }

    @Test
    fun deleteRemovesPdfFolderAndSourceFile() {
        val doc = store.createPdf(pdf(1, 2, 3), "Da eliminare", 1)
        assertTrue(store.pdfFile(doc).exists())

        store.delete(doc.id)

        assertFalse(File(tmp.root, doc.id).exists())
        assertEquals(null, store.get(doc.id))
    }
}
