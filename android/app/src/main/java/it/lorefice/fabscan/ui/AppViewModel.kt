package it.lorefice.fabscan.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.lorefice.fabscan.android.Exporter
import it.lorefice.fabscan.android.IdCard
import it.lorefice.fabscan.android.PdfPasswordException
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.android.PdfOpenException
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.Renderer
import it.lorefice.fabscan.ui.tools.edit.signaturesDir
import it.lorefice.fabscan.core.ArchiveBackup
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.Filter
import it.lorefice.fabscan.core.IdCardSize
import it.lorefice.fabscan.core.IdCardType
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.core.defaultName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Un documento appena spostato nel cestino: la schermata offre di annullare. */
data class UndoEvent(val text: String, val docId: String)

/** Un PDF protetto da password in attesa che l'utente la scriva. */
class PasswordPrompt(val name: String, val wrong: Boolean, val uri: Uri, val onCreated: (String) -> Unit)

/** Spazio occupato da un documento. */
data class DocSize(val doc: ScanDocument, val bytes: Long)

data class StorageReport(val totalBytes: Long, val heaviest: List<DocSize>)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = ArchiveStore(File(app.filesDir, "archive"))
    val renderer = Renderer(store)

    private val prefs = app.getSharedPreferences("scanpdf", Context.MODE_PRIVATE)

    private val _documents = MutableStateFlow<List<ScanDocument>>(emptyList())
    val documents: StateFlow<List<ScanDocument>> = _documents.asStateFlow()

    private val _trash = MutableStateFlow<List<ScanDocument>>(emptyList())
    val trash: StateFlow<List<ScanDocument>> = _trash.asStateFlow()

    private val _undo = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val undoEvents: SharedFlow<UndoEvent> = _undo.asSharedFlow()

    private val _passwordPrompt = MutableStateFlow<PasswordPrompt?>(null)
    val passwordPrompt: StateFlow<PasswordPrompt?> = _passwordPrompt.asStateFlow()

    private val _backupDue = MutableStateFlow(false)
    val backupDue: StateFlow<Boolean> = _backupDue.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _buildingPdf = MutableStateFlow(false)
    val buildingPdf: StateFlow<Boolean> = _buildingPdf.asStateFlow()

    init {
        if (!prefs.contains("firstSeen")) prefs.edit().putLong("firstSeen", System.currentTimeMillis()).apply()
        refresh()
    }

    fun lastFolder(): Uri? = prefs.getString("lastFolder", null)?.let(Uri::parse)

    fun refresh() {
        viewModelScope.launch {
            try {
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun createFromScan(files: List<File>, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val doc = withContext(Dispatchers.IO) {
                    store.create(files, defaultName(System.currentTimeMillis()))
                }
                renderer.writeThumb(doc)
                reload()
                onCreated(doc.id)
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun importPdf(uri: Uri, password: String? = null, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val name = pdfDisplayName(ctx, uri)
                val doc = withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "incoming").apply { mkdirs() }
                    val tmp = File(dir, "${UUID.randomUUID()}.pdf")
                    val input = requireNotNull(ctx.contentResolver.openInputStream(uri)) {
                        "Impossibile leggere il file selezionato"
                    }
                    var unlocked: File? = null
                    try {
                        input.use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }
                        // Un PDF protetto si apre con la password e si salva senza protezione.
                        val usable = PdfTools.unlockForImport(File(ctx.cacheDir, "work").apply { mkdirs() }, tmp, password)
                        if (usable != tmp) unlocked = usable
                        val count = PdfOps.pageCount(usable)
                        store.createPdf(usable, name, count)
                    } finally {
                        tmp.delete()
                        unlocked?.delete()
                    }
                }
                _passwordPrompt.value = null
                writePdfThumb(doc)
                reload()
                onCreated(doc.id)
            } catch (e: PdfPasswordException) {
                _passwordPrompt.value = PasswordPrompt(pdfDisplayName(getApplication(), uri), e.wrong, uri, onCreated)
            } catch (e: PdfOpenException) {
                _messages.emit("Impossibile aprire questo PDF: ${e.message}")
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun submitPassword(password: String) {
        val prompt = _passwordPrompt.value ?: return
        importPdf(prompt.uri, password, prompt.onCreated)
    }

    fun cancelPassword() {
        _passwordPrompt.value = null
    }

    fun message(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }

    fun createPdfs(items: List<Pair<File, String>>, onCreated: (List<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val ids = mutableListOf<String>()
                for ((file, name) in items) {
                    val doc = withContext(Dispatchers.IO) {
                        val count = PdfOps.pageCount(file)
                        store.createPdf(file, name, count)
                    }
                    writePdfThumb(doc)
                    ids.add(doc.id)
                }
                reload()
                onCreated(ids)
            } catch (e: PdfOpenException) {
                _messages.emit("Impossibile aprire questo PDF: ${e.message}")
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    private fun pdfDisplayName(ctx: Context, uri: Uri): String {
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
        val base = name?.trim().orEmpty().ifEmpty { "Documento PDF" }
        return if (base.endsWith(".pdf", ignoreCase = true)) base.dropLast(4) else base
    }

    private suspend fun writePdfThumb(doc: ScanDocument) {
        val bitmap = PdfOps.renderPage(store.pdfFile(doc), 0, 360)
        try {
            withContext(Dispatchers.IO) {
                FileOutputStream(store.thumbFile(doc)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    fun addPages(id: String, files: List<File>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { store.addPages(id, files) }
                reload()
                onDone()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun update(doc: ScanDocument) {
        viewModelScope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { store.save(doc) }
                renderer.writeThumb(saved)
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun rename(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val doc = requireNotNull(store.get(id)) { "Documento inesistente: $id" }
                    store.save(doc.copy(name = trimmed))
                }
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    /** Sposta il documento nel cestino (recuperabile per 30 giorni) e propone di annullare. */
    fun delete(id: String) {
        viewModelScope.launch {
            try {
                val trashed = withContext(Dispatchers.IO) { store.moveToTrash(id) }
                reload()
                if (trashed != null) _undo.emit(UndoEvent("«${trashed.name}» spostato nel cestino", id))
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun restore(id: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { store.restore(id) }
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun deleteForever(id: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { store.delete(id) }
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { store.listTrash().forEach { store.delete(it.id) } }
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    /** Spazio occupato dall'archivio (cestino compreso) e documenti più pesanti. */
    suspend fun storageReport(): StorageReport = withContext(Dispatchers.IO) {
        val all = store.list() + store.listTrash()
        val sizes = all.map { DocSize(it, store.sizeOf(it.id)) }
        StorageReport(sizes.sumOf { it.bytes }, sizes.sortedByDescending { it.bytes }.take(8))
    }

    // ---- copia di sicurezza

    fun lastBackupAt(): Long? = prefs.getLong("lastBackup", 0L).takeIf { it > 0 }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val stats = withContext(Dispatchers.IO) {
                    val out = requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")) {
                        "Impossibile aprire la destinazione"
                    }
                    out.use { ArchiveBackup.export(store.rootDir, signaturesDir(ctx), it) }
                }
                prefs.edit().putLong("lastBackup", System.currentTimeMillis()).apply()
                updateBackupDue()
                _messages.emit("Copia salvata: ${stats.documents} documenti, ${stats.signatures} firme")
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val result = withContext(Dispatchers.IO) {
                    val input = requireNotNull(ctx.contentResolver.openInputStream(uri)) {
                        "Impossibile leggere il file"
                    }
                    input.use { ArchiveBackup.import(it, store.rootDir, signaturesDir(ctx)) }
                }
                reload()
                _messages.emit(
                    when {
                        result.added == 0 && result.alreadyPresent == 0 && result.invalid == 0 ->
                            "Il file non contiene documenti FabScan"
                        else -> "Ripristinati ${result.added} documenti" +
                            (if (result.alreadyPresent > 0) " (${result.alreadyPresent} già presenti)" else "") +
                            (if (result.signatures > 0) ", ${result.signatures} firme" else "")
                    }
                )
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    /** Promemoria: ultimo backup più vecchio di 30 giorni (7 se non è mai stato fatto) e archivio non vuoto. */
    private fun updateBackupDue() {
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        val last = prefs.getLong("lastBackup", 0L)
        val snooze = prefs.getLong("backupSnoozeUntil", 0L)
        val reference = if (last > 0) last else prefs.getLong("firstSeen", now)
        val gapDays = if (last > 0) 30 else 7
        _backupDue.value = _documents.value.isNotEmpty() && now >= snooze && now - reference >= gapDays * day
    }

    fun snoozeBackupReminder() {
        prefs.edit().putLong("backupSnoozeUntil", System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000).apply()
        updateBackupDue()
    }

    // ---- documento d'identità

    fun createIdCard(
        front: File,
        back: File?,
        type: IdCardType,
        size: IdCardSize,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val doc = withContext(Dispatchers.Default) {
                    val page = IdCard.compose(ctx, front, back, size, type)
                    try {
                        val created = store.create(listOf(page), "${type.label} ${defaultName(System.currentTimeMillis()).removePrefix("Scansione ")}")
                        // Documenti d'identità e passaporto restano a colori: il bianco e nero li rovinerebbe.
                        store.save(created.copy(filter = Filter.ORIGINAL))
                    } finally {
                        page.delete()
                    }
                }
                renderer.writeThumb(doc)
                reload()
                onCreated(doc.id)
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun removePage(id: String, pageId: String) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val firstPageId = store.get(id)?.pages?.firstOrNull()?.id
                    val saved = store.removePage(id, pageId)
                    if (saved.pages.isEmpty()) {
                        store.delete(id)
                        null to false
                    } else {
                        saved to (firstPageId == pageId)
                    }
                }
                val saved = result.first
                if (saved != null && result.second) renderer.writeThumb(saved)
                reload()
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    fun buildPdfTo(doc: ScanDocument, uri: Uri) {
        if (_buildingPdf.value) return
        _buildingPdf.value = true
        viewModelScope.launch {
            try {
                Exporter.writeTo(getApplication<Application>(), uri) { out ->
                    if (doc.kind == DocKind.PDF) {
                        withContext(Dispatchers.IO) {
                            store.pdfFile(doc).inputStream().use { it.copyTo(out) }
                        }
                    } else {
                        renderer.buildPdf(doc, out)
                    }
                }
                prefs.edit().putString("lastFolder", uri.toString()).apply()
                _messages.emit("PDF salvato")
            } catch (e: Exception) {
                reportError(e)
            } finally {
                _buildingPdf.value = false
            }
        }
    }

    fun buildShareFile(doc: ScanDocument, onReady: (File) -> Unit) {
        if (_buildingPdf.value) return
        _buildingPdf.value = true
        viewModelScope.launch {
            try {
                val file = Exporter.shareFile(getApplication<Application>(), doc.name)
                withContext(Dispatchers.IO) {
                    if (doc.kind == DocKind.PDF) {
                        store.pdfFile(doc).copyTo(file, overwrite = true)
                    } else {
                        FileOutputStream(file).use { out -> renderer.buildPdf(doc, out) }
                    }
                }
                onReady(file)
            } catch (e: Exception) {
                reportError(e)
            } finally {
                _buildingPdf.value = false
            }
        }
    }

    private suspend fun reload() {
        withContext(Dispatchers.IO) {
            store.purgeExpired()
            _documents.value = store.list()
            _trash.value = store.listTrash()
        }
        updateBackupDue()
    }

    private suspend fun reportError(e: Exception) {
        _messages.emit("Operazione non riuscita: ${e.message ?: "errore sconosciuto"}")
    }
}
