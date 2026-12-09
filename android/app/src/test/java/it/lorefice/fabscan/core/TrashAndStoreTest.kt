package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrashAndStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun store() = ArchiveStore(File(tmp.root, "archive").apply { mkdirs() }) { now }

    private fun image(n: Int): File = tmp.newFile().apply { writeBytes(ByteArray(n) { 1 }) }

    @Test
    fun trashedDocumentLeavesListAndComesBack() {
        val s = store()
        val doc = s.create(listOf(image(10)), "Fattura")
        now += 5
        s.moveToTrash(doc.id)

        assertTrue(s.list().isEmpty())
        assertEquals(listOf(doc.id), s.listTrash().map { it.id })
        assertEquals(now, s.get(doc.id)?.deletedAt)

        val before = s.get(doc.id)!!.updatedAt
        s.restore(doc.id)
        assertEquals(listOf(doc.id), s.list().map { it.id })
        assertNull(s.get(doc.id)?.deletedAt)
        assertEquals(before, s.get(doc.id)?.updatedAt)
    }

    @Test
    fun purgeRemovesOnlyExpiredTrash() {
        val s = store()
        val old = s.create(listOf(image(10)), "Vecchio")
        val recent = s.create(listOf(image(10)), "Recente")
        val kept = s.create(listOf(image(10)), "Normale")
        s.moveToTrash(old.id)
        now += 20 * day
        s.moveToTrash(recent.id)
        now += 11 * day // il vecchio ha 31 giorni, il recente 11

        assertEquals(1, s.purgeExpired())
        assertNull(s.get(old.id))
        assertNotNull(s.get(recent.id))
        assertNotNull(s.get(kept.id))
        assertFalse(File(tmp.root, "archive/${old.id}").exists())
    }

    @Test
    fun sizeOfCountsAllFilesOfTheDocument() {
        val s = store()
        val doc = s.create(listOf(image(1000), image(500)), "Pesante")
        val size = s.sizeOf(doc.id)
        assertTrue("size=$size", size >= 1500)
    }

    @Test
    fun cachedReadSeesChangesMadeThroughTheStore() {
        val s = store()
        val doc = s.create(listOf(image(10)), "Uno")
        assertEquals("Uno", s.list().single().name)
        s.save(s.get(doc.id)!!.copy(name = "Due"))
        assertEquals("Due", s.list().single().name)
        s.delete(doc.id)
        assertTrue(s.list().isEmpty())
    }

    @Test
    fun oldDocumentJsonWithoutNewFieldsStillLoads() {
        val s = store()
        val dir = File(tmp.root, "archive/vecchio").apply { mkdirs() }
        File(dir, "doc.json").writeText(
            """{"id":"vecchio","name":"Da v1","createdAt":1,"updatedAt":2,"filter":"BW","pages":[]}"""
        )
        val doc = s.get("vecchio")!!
        assertTrue(doc.adjust.isNeutral)
        assertNull(doc.deletedAt)
    }
}
