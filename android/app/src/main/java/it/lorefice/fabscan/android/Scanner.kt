package it.lorefice.fabscan.android

import android.content.Context
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.util.UUID

object Scanner {
    fun options(): GmsDocumentScannerOptions =
        GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setGalleryImportAllowed(true)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .build()

    /** Una sola pagina (per fronte e retro di un documento d'identità). */
    fun singlePageOptions(): GmsDocumentScannerOptions =
        GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setGalleryImportAllowed(true)
            .setPageLimit(1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .build()

    fun resultImages(ctx: Context, result: GmsDocumentScanningResult): List<File> {
        val dir = File(ctx.cacheDir, "incoming").apply { mkdirs() }
        return result.pages.orEmpty().map { page ->
            val target = File(dir, "${UUID.randomUUID()}.jpg")
            val input = requireNotNull(ctx.contentResolver.openInputStream(page.imageUri)) {
                "Impossibile leggere l'immagine scansionata"
            }
            input.use { src -> target.outputStream().use { dst -> src.copyTo(dst) } }
            target
        }
    }
}
