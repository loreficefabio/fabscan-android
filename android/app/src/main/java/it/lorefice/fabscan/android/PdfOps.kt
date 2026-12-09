package it.lorefice.fabscan.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

open class PdfOpenException(message: String) : Exception(message)

/** Il PDF ha una password per aprirlo: [wrong] è vero se quella data non era giusta. */
class PdfPasswordException(val wrong: Boolean) :
    PdfOpenException(if (wrong) "password errata" else "il PDF è protetto da password")

data class PageInfo(val width: Float, val height: Float, val rotation: Int)

object PdfOps {
    suspend fun pageInfo(file: File, index: Int): PageInfo =
        withContext(Dispatchers.IO) {
            PDDocument.load(file).use { doc ->
                val page = doc.getPage(index)
                PageInfo(
                    page.mediaBox.width,
                    page.mediaBox.height,
                    ((page.rotation % 360) + 360) % 360,
                )
            }
        }

    fun pageCount(file: File): Int {
        try {
            PDDocument.load(file).use { doc ->
                if (doc.isEncrypted) throw PdfPasswordException(wrong = false)
                return doc.numberOfPages
            }
        } catch (e: PdfOpenException) {
            throw e
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordException(wrong = false)
        } catch (e: Exception) {
            throw PdfOpenException("file illeggibile o rovinato")
        }
    }

    fun imagePageCount(file: File): Int =
        PDDocument.load(file).use { doc ->
            (0 until doc.numberOfPages).count { index ->
                val resources = doc.getPage(index).resources
                resources != null && resources.xObjectNames.toList().any { resources.isImageXObject(it) }
            }
        }

    suspend fun renderPage(file: File, index: Int, maxSide: Int): Bitmap =
        withContext(Dispatchers.IO) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.openPage(index).use { page ->
                        val scale = maxSide.toDouble() / max(page.width, page.height)
                        val width = max(1, (page.width * scale).roundToInt())
                        val height = max(1, (page.height * scale).roundToInt())
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        }

    suspend fun scanToPdfFile(ctx: Context, renderer: Renderer, doc: ScanDocument): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "work").apply { mkdirs() }
            val target = File(dir, "${doc.id}.pdf")
            FileOutputStream(target).use { out -> renderer.buildPdf(doc, out) }
            target
        }

    suspend fun sourcePdf(ctx: Context, store: ArchiveStore, renderer: Renderer, doc: ScanDocument): File =
        if (doc.kind == DocKind.PDF) store.pdfFile(doc) else scanToPdfFile(ctx, renderer, doc)
}
