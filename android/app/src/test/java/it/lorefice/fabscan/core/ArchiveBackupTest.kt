package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveBackupTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun makeStore(name: String): Pair<File, ArchiveStore> {
        val root = File(tmp.root, name).apply { mkdirs() }
        return root to ArchiveStore(root)
    }

    private fun image(bytes: ByteArray): File = tmp.newFile().apply { writeBytes(bytes) }

    @Test
    fun exportThenImportRestoresDocumentsAndSignatures() {
        val (srcRoot, src) = makeStore("src")
        val doc = src.create(listOf(image(byteArrayOf(1, 2, 3)), image(byteArrayOf(4, 5))), "Bolletta")
        val trashed = src.create(listOf(image(byteArrayOf(9))), "Vecchio")
        src.moveToTrash(trashed.id)
        val sigDir = File(tmp.root, "sigSrc").apply { mkdirs() }
        File(sigDir, "sig-1.png").writeBytes(byteArrayOf(7, 7))

        val zip = ByteArrayOutputStream()
        val stats = ArchiveBackup.export(srcRoot, sigDir, zip)
        assertEquals(2, stats.documents)
        assertEquals(1, stats.signatures)

        val (dstRoot, dst) = makeStore("dst")
        val dstSig = File(tmp.root, "sigDst")
        val result = ArchiveBackup.import(ByteArrayInputStream(zip.toByteArray()), dstRoot, dstSig)
        assertEquals(2, result.added)
        assertEquals(0, result.alreadyPresent)
        assertEquals(1, result.signatures)

        val back = requireNotNull(dst.get(doc.id))
        assertEquals("Bolletta", back.name)
        assertEquals(2, back.pages.size)
        assertEquals(listOf<Byte>(1, 2, 3), dst.pageFile(back, back.pages[0]).readBytes().toList())
        assertEquals(1, dst.list().size)
        assertEquals(1, dst.listTrash().size)
        assertTrue(File(dstSig, "sig-1.png").isFile)
        assertFalse(tmp.root.listFiles().orEmpty().any { it.name.startsWith("import-") })
    }

    @Test
    fun importNeverOverwritesExistingDocuments() {
        val (srcRoot, src) = makeStore("src")
        val doc = src.create(listOf(image(byteArrayOf(1))), "Originale")
        val zip = ByteArrayOutputStream().also { ArchiveBackup.export(srcRoot, null, it) }

        src.save(requireNotNull(src.get(doc.id)).copy(name = "Rinominato dopo il backup"))
        val result = ArchiveBackup.import(ByteArrayInputStream(zip.toByteArray()), srcRoot, null)

        assertEquals(0, result.added)
        assertEquals(1, result.alreadyPresent)
        assertEquals("Rinominato dopo il backup", src.get(doc.id)?.name)
    }

    @Test
    fun maliciousEntriesAreIgnored() {
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { z ->
            fun put(name: String, data: String) {
                z.putNextEntry(ZipEntry(name)); z.write(data.toByteArray()); z.closeEntry()
            }
            put("archive/../../fuori.txt", "x")
            put("archive//assoluto/doc.json", "x")
            put("archive/senza-descrizione/pages/a.jpg", "x")
            put("signatures/../fuori.png", "x")
        }
        val (root, _) = makeStore("dst")
        val sig = File(tmp.root, "sig")
        val result = ArchiveBackup.import(ByteArrayInputStream(zip.toByteArray()), root, sig)

        assertEquals(0, result.added)
        assertEquals(1, result.invalid)
        assertEquals(0, result.signatures)
        assertFalse(File(tmp.root, "fuori.txt").exists())
        assertFalse(File(tmp.root.parentFile, "fuori.txt").exists())
        assertFalse(File(tmp.root, "fuori.png").exists())
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }
}

class ArchiveBackupSecurityTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun zipWithDoc(folder: String, json: String): ByteArray {
        val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { z ->
            z.putNextEntry(ZipEntry("archive/$folder/doc.json")); z.write(json.toByteArray()); z.closeEntry()
        }
        return zip.toByteArray()
    }

    private fun importZip(bytes: ByteArray): Pair<ArchiveBackup.ImportResult, File> {
        val root = File(tmp.root, "archive").apply { mkdirs() }
        return ArchiveBackup.import(ByteArrayInputStream(bytes), root, null) to root
    }

    @Test
    fun docWhoseIdDiffersFromItsFolderIsRejected() {
        val (r, root) = importZip(zipWithDoc("abc", """{"id":"..","name":"x","createdAt":1,"updatedAt":1,"pages":[]}"""))
        assertEquals(0, r.added)
        assertEquals(1, r.invalid)
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun docWithPagePathOutsideItsFolderIsRejected() {
        val json = """{"id":"abc","name":"x","createdAt":1,"updatedAt":1,"pages":[{"id":"p","file":"../../altro.jpg"}]}"""
        val (r, _) = importZip(zipWithDoc("abc", json))
        assertEquals(0, r.added)
        assertEquals(1, r.invalid)
    }

    @Test
    fun wellFormedDocIsAccepted() {
        val json = """{"id":"abc-123","name":"x","createdAt":1,"updatedAt":1,"pages":[{"id":"p","file":"pages/p1.jpg"}]}"""
        val (r, root) = importZip(zipWithDoc("abc-123", json))
        assertEquals(1, r.added)
        assertTrue(File(root, "abc-123/doc.json").isFile)
    }

    @Test
    fun storeRefusesUnsafeIds() {
        val store = ArchiveStore(File(tmp.root, "store").apply { mkdirs() })
        assertEquals(null, store.get(".."))
        assertEquals(null, store.get("../store"))
        assertEquals(0L, store.sizeOf(".."))
        var refused = false
        try { store.delete("..") } catch (e: IllegalArgumentException) { refused = true }
        assertTrue(refused)
        assertTrue(tmp.root.exists())
    }
}
