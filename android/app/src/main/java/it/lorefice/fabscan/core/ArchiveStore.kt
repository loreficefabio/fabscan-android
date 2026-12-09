package it.lorefice.fabscan.core

import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class ArchiveStore(
    private val root: File,
    private val clock: () -> Long = System::currentTimeMillis
) {
    /** Cartella dell'archivio (serve alla copia di sicurezza). */
    val rootDir: File get() = root

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    @Synchronized
    fun create(imageFiles: List<File>, name: String): ScanDocument {
        val id = UUID.randomUUID().toString()
        val now = clock()
        val pages = copyPages(id, imageFiles)
        val doc = ScanDocument(id = id, name = name, createdAt = now, updatedAt = now, pages = pages)
        writeDoc(doc)
        return doc
    }

    @Synchronized
    fun createPdf(source: File, name: String, pageCount: Int): ScanDocument {
        val id = UUID.randomUUID().toString()
        val now = clock()
        val dir = File(root, id).apply { mkdirs() }
        Files.copy(source.toPath(), File(dir, "source.pdf").toPath(), StandardCopyOption.REPLACE_EXISTING)
        val doc = ScanDocument(
            id = id,
            name = name,
            createdAt = now,
            updatedAt = now,
            pages = emptyList(),
            kind = DocKind.PDF,
            pageCount = pageCount
        )
        writeDoc(doc)
        return doc
    }

    /** Documenti dell'archivio (il cestino è escluso), dal più recente. */
    fun list(): List<ScanDocument> = listAll().filter { it.deletedAt == null }

    /** Documenti nel cestino, dal più recentemente eliminato. */
    fun listTrash(): List<ScanDocument> =
        listAll().filter { it.deletedAt != null }.sortedByDescending { it.deletedAt }

    private fun listAll(): List<ScanDocument> =
        root.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { readDoc(it) }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()

    /** Sposta un documento nel cestino: resta recuperabile per [Trash.RETENTION_DAYS] giorni. */
    @Synchronized
    fun moveToTrash(id: String): ScanDocument? {
        val doc = get(id) ?: return null
        if (doc.deletedAt != null) return doc
        val trashed = doc.copy(deletedAt = clock())
        writeDoc(trashed)
        return trashed
    }

    /** Toglie un documento dal cestino senza cambiarne la data di ultima modifica. */
    @Synchronized
    fun restore(id: String): ScanDocument? {
        val doc = get(id) ?: return null
        val restored = doc.copy(deletedAt = null)
        writeDoc(restored)
        return restored
    }

    /** Cancella definitivamente i documenti nel cestino da più di [Trash.RETENTION_DAYS] giorni. */
    @Synchronized
    fun purgeExpired(now: Long = clock()): Int {
        val expired = listTrash().filter { Trash.isExpired(it, now) }
        expired.forEach { delete(it.id) }
        return expired.size
    }

    /** Spazio occupato da un documento (pagine, PDF, miniatura) in byte. */
    fun sizeOf(id: String): Long =
        if (!DocValidation.isSafeId(id)) 0L else File(root, id).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun get(id: String): ScanDocument? =
        if (DocValidation.isSafeId(id)) readDoc(File(root, id)) else null

    @Synchronized
    fun save(doc: ScanDocument): ScanDocument {
        val updated = doc.copy(updatedAt = clock())
        writeDoc(updated)
        return updated
    }

    @Synchronized
    fun addPages(id: String, imageFiles: List<File>): ScanDocument {
        val doc = requireNotNull(get(id)) { "Documento inesistente: $id" }
        val newPages = copyPages(id, imageFiles)
        return save(doc.copy(pages = doc.pages + newPages))
    }

    @Synchronized
    fun removePage(id: String, pageId: String): ScanDocument {
        val doc = requireNotNull(get(id)) { "Documento inesistente: $id" }
        val page = doc.pages.find { it.id == pageId }
        if (page != null) pageFile(doc, page).delete()
        return save(doc.copy(pages = doc.pages.filterNot { it.id == pageId }))
    }

    @Synchronized
    fun delete(id: String) {
        require(DocValidation.isSafeId(id)) { "Identificativo non valido" }
        File(root, id).deleteRecursively()
        synchronized(cache) { cache.remove(id) }
    }

    fun pageFile(doc: ScanDocument, page: Page): File {
        require(DocValidation.isSafeId(doc.id) && DocValidation.isSafePageFile(page.file)) { "Percorso non valido" }
        val dir = File(root, doc.id)
        val file = File(dir, page.file)
        require(DocValidation.isInside(dir, file)) { "Percorso non valido" }
        return file
    }

    fun thumbFile(doc: ScanDocument): File = File(File(root, doc.id), "thumb.jpg")

    fun pdfFile(doc: ScanDocument): File = File(File(root, doc.id), "source.pdf")

    private fun copyPages(docId: String, imageFiles: List<File>): List<Page> {
        val pagesDir = File(File(root, docId), "pages").apply { mkdirs() }
        return imageFiles.map { src ->
            val pageId = UUID.randomUUID().toString()
            Files.copy(
                src.toPath(),
                File(pagesDir, "$pageId.jpg").toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
            Page(id = pageId, file = "pages/$pageId.jpg")
        }
    }

    // Il file di descrizione si rilegge solo se è cambiato (data e dimensione): con molti documenti
    // l'apertura dell'archivio non rifà ogni volta tutta la lettura e l'analisi.
    private class Cached(val modified: Long, val length: Long, val doc: ScanDocument)

    private val cache = HashMap<String, Cached>()

    private fun readDoc(dir: File): ScanDocument? {
        val file = File(dir, "doc.json")
        if (!file.isFile) {
            synchronized(cache) { cache.remove(dir.name) }
            return null
        }
        val modified = file.lastModified()
        val length = file.length()
        synchronized(cache) {
            val hit = cache[dir.name]
            if (hit != null && hit.modified == modified && hit.length == length) return hit.doc
        }
        return try {
            val doc = json.decodeFromString(ScanDocument.serializer(), file.readText())
            if (!DocValidation.isSafe(doc, dir.name)) return null
            synchronized(cache) { cache[dir.name] = Cached(modified, length, doc) }
            doc
        } catch (e: Exception) {
            null
        }
    }

    private fun writeDoc(doc: ScanDocument) {
        require(DocValidation.isSafeId(doc.id)) { "Identificativo non valido" }
        val dir = File(root, doc.id).apply { mkdirs() }
        val tmp = File(dir, "doc.json.tmp")
        val target = File(dir, "doc.json")
        synchronized(cache) { cache.remove(doc.id) }
        tmp.writeText(json.encodeToString(ScanDocument.serializer(), doc))
        try {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

private val nameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm")

fun defaultName(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    "Scansione " + nameFormatter.format(Instant.ofEpochMilli(epochMs).atZone(zone))
