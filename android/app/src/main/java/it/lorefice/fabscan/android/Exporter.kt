package it.lorefice.fabscan.android

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

object Exporter {
    private const val FORBIDDEN_CHARS = "/\\:*?\"<>|"

    fun pdfFileName(docName: String): String {
        val cleaned = docName.filterNot { it in FORBIDDEN_CHARS || it.isISOControl() }.trim()
        val base = cleaned.ifEmpty { "Scansione" }
        return if (base.endsWith(".pdf", ignoreCase = true)) base else "$base.pdf"
    }

    fun shareIntent(ctx: Context, pdf: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", pdf)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Condividi PDF")
    }

    fun createDocumentIntent(fileName: String, lastFolder: Uri?): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_TITLE, fileName)
            if (lastFolder != null) putExtra(DocumentsContract.EXTRA_INITIAL_URI, lastFolder)
        }

    suspend fun writeTo(ctx: Context, uri: Uri, write: suspend (OutputStream) -> Unit) {
        withContext(Dispatchers.IO) {
            val out = requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")) {
                "Impossibile aprire la destinazione: $uri"
            }
            out.use { write(it) }
        }
    }

    fun shareFile(ctx: Context, docName: String): File {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, pdfFileName(docName))
    }
}
