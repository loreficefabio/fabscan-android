package it.lorefice.fabscan.core

import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Copia di sicurezza dell'archivio in un solo file .zip: tutti i documenti (anche quelli nel cestino) e le
 * firme salvate. Il ripristino aggiunge ciò che manca e non sovrascrive mai un documento già presente.
 */
object ArchiveBackup {
    private const val ARCHIVE = "archive/"
    private const val SIGNATURES = "signatures/"

    data class ExportStats(val documents: Int, val signatures: Int)

    data class ImportResult(val added: Int, val alreadyPresent: Int, val invalid: Int, val signatures: Int)

    fun export(archiveRoot: File, signaturesDir: File?, out: OutputStream): ExportStats {
        var documents = 0
        var signatures = 0
        ZipOutputStream(out.buffered()).use { zip ->
            archiveRoot.listFiles()?.filter { it.isDirectory && File(it, "doc.json").isFile }?.forEach { dir ->
                documents++
                dir.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { file ->
                    val rel = file.relativeTo(archiveRoot).invariantSeparatorsPath
                    addFile(zip, ARCHIVE + rel, file)
                }
            }
            signaturesDir?.listFiles()?.filter { it.isFile && it.extension == "png" }?.forEach { file ->
                signatures++
                addFile(zip, SIGNATURES + file.name, file)
            }
        }
        return ExportStats(documents, signatures)
    }

    private fun addFile(zip: ZipOutputStream, name: String, file: File) {
        zip.putNextEntry(ZipEntry(name).apply { time = file.lastModified() })
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    fun import(input: InputStream, archiveRoot: File, signaturesDir: File?): ImportResult {
        archiveRoot.mkdirs()
        val staging = File(archiveRoot.parentFile ?: archiveRoot, "import-${UUID.randomUUID()}")
        val stagingCanonical = staging.apply { mkdirs() }.canonicalFile
        val signaturesFound = mutableListOf<String>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name.replace('\\', '/')
                    when {
                        name.startsWith(ARCHIVE) -> {
                            val target = safeTarget(stagingCanonical, name.removePrefix(ARCHIVE)) ?: continue
                            target.parentFile?.mkdirs()
                            target.outputStream().use { zip.copyTo(it) }
                        }
                        name.startsWith(SIGNATURES) && signaturesDir != null -> {
                            val leaf = name.removePrefix(SIGNATURES)
                            if (leaf.contains('/') || !leaf.endsWith(".png")) continue
                            val target = safeTarget(stagingCanonical, "sig/$leaf") ?: continue
                            target.parentFile?.mkdirs()
                            target.outputStream().use { zip.copyTo(it) }
                            signaturesFound.add(leaf)
                        }
                    }
                }
            }
            var added = 0
            var present = 0
            var invalid = 0
            stagingCanonical.listFiles()?.filter { it.isDirectory && it.name != "sig" }?.forEach { dir ->
                val target = File(archiveRoot, dir.name)
                when {
                    !isValidBackupDoc(dir) -> invalid++
                    target.exists() -> present++
                    dir.renameTo(target) -> added++
                    else -> {
                        dir.copyRecursively(target, overwrite = false)
                        added++
                    }
                }
            }
            var sigAdded = 0
            if (signaturesDir != null) {
                signaturesDir.mkdirs()
                signaturesFound.forEach { leaf ->
                    val target = File(signaturesDir, leaf)
                    if (!target.exists()) {
                        File(stagingCanonical, "sig/$leaf").copyTo(target)
                        sigAdded++
                    }
                }
            }
            return ImportResult(added, present, invalid, sigAdded)
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Il documento della copia deve avere id uguale al nome della cartella e solo percorsi semplici. */
    private fun isValidBackupDoc(dir: File): Boolean {
        val file = File(dir, "doc.json")
        if (!file.isFile) return false
        return try {
            val doc = Json { ignoreUnknownKeys = true }.decodeFromString(ScanDocument.serializer(), file.readText())
            DocValidation.isSafe(doc, dir.name)
        } catch (e: Exception) {
            false
        }
    }

    /** Percorso dentro [base] per [relative]; null se esce dalla cartella (voci "../" o assolute). */
    private fun safeTarget(base: File, relative: String): File? {
        if (relative.isEmpty() || relative.startsWith("/")) return null
        val target = File(base, relative).canonicalFile
        return if (target.path.startsWith(base.path + File.separator)) target else null
    }
}
