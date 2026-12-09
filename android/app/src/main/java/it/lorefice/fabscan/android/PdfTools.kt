package it.lorefice.fabscan.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import it.lorefice.fabscan.core.CompressionLevel
import it.lorefice.fabscan.core.CompressionStep
import it.lorefice.fabscan.core.CropRect
import it.lorefice.fabscan.core.OcrMapping
import it.lorefice.fabscan.core.RedactionGeometry
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class PageOp(val sourceIndex: Int, val extraRotation: Int)

object PdfTools {
    fun organize(workDir: File, input: File, ops: List<PageOp>, onProgress: (Int) -> Unit = {}): File {
        require(ops.isNotEmpty()) { "Nessuna pagina da salvare" }
        load(input).use { src ->
            ops.forEach {
                require(it.sourceIndex in 0 until src.numberOfPages) {
                    "Pagina ${it.sourceIndex + 1} inesistente nel documento"
                }
            }
            PDDocument().use { out ->
                ops.forEachIndexed { i, op ->
                    val srcPage = src.getPage(op.sourceIndex)
                    val rotation = ((srcPage.rotation + op.extraRotation) % 360 + 360) % 360
                    val dict = cloneDictionary(srcPage.cosObject)
                    dict.setInt(COSName.ROTATE, rotation)
                    out.addPage(PDPage(dict))
                    onProgress(i + 1)
                }
                return saveTo(workDir, out, "organize")
            }
        }
    }

    fun split(workDir: File, input: File, ranges: List<IntRange>, onProgress: (Int) -> Unit = {}): List<File> {
        require(ranges.isNotEmpty()) { "Nessun intervallo indicato" }
        load(input).use { src ->
            var done = 0
            return ranges.mapIndexed { part, range ->
                require(range.first >= 0 && range.last < src.numberOfPages) {
                    "Pagina ${range.last + 1} inesistente nel documento"
                }
                PDDocument().use { out ->
                    for (index in range) {
                        out.addPage(PDPage(cloneDictionary(src.getPage(index).cosObject)))
                        done++
                        onProgress(done)
                    }
                    saveTo(workDir, out, "split-${part + 1}")
                }
            }
        }
    }

    fun merge(workDir: File, inputs: List<File>, onProgress: (Int) -> Unit = {}): File {
        require(inputs.size >= 2) { "Seleziona almeno due documenti" }
        val sources = mutableListOf<PDDocument>()
        try {
            inputs.forEach { sources.add(load(it)) }
            PDDocument().use { out ->
                var done = 0
                sources.forEach { src ->
                    for (index in 0 until src.numberOfPages) {
                        out.addPage(PDPage(cloneDictionary(src.getPage(index).cosObject)))
                        done++
                        onProgress(done)
                    }
                }
                return saveTo(workDir, out, "merge")
            }
        } finally {
            sources.forEach { runCatching { it.close() } }
        }
    }

    fun compress(workDir: File, input: File, level: CompressionLevel, onProgress: (Int) -> Unit = {}): File =
        compress(workDir, input, level.step, onProgress)

    fun compress(workDir: File, input: File, step: CompressionStep, onProgress: (Int) -> Unit = {}): File {
        load(input).use { doc ->
            for (index in 0 until doc.numberOfPages) {
                val page = doc.getPage(index)
                val resources = page.resources
                if (resources != null) {
                    val mediaBox = page.mediaBox
                    resources.xObjectNames.toList().forEach { name ->
                        if (resources.isImageXObject(name)) {
                            // Un'immagine non ricodificabile (formato esotico) resta com'è.
                            runCatching {
                                val image = resources.getXObject(name) as PDImageXObject
                                val (targetW, targetH) = step.targetPixels(
                                    mediaBox.width, mediaBox.height, image.width, image.height
                                )
                                // Mai caricare l'immagine intera: lettura già ridotta e limite di pixel
                                // (un PDF con un'immagine enorme non deve esaurire la memoria).
                                val sub = CompressionLevel.subsampling(image.width, image.height, targetW, targetH)
                                if (!CompressionLevel.isDecodable(image.width, image.height, sub)) return@runCatching
                                val original = decodeSubsampled(image, sub)
                                    ?: error("decodifica non riuscita")
                                val scaled = if (targetW == original.width && targetH == original.height) {
                                    original
                                } else {
                                    Bitmap.createScaledBitmap(original, targetW, targetH, true)
                                }
                                try {
                                    val jpeg = JPEGFactory.createFromImage(doc, scaled, step.quality / 100f)
                                    resources.put(name, jpeg)
                                } finally {
                                    if (scaled != original) scaled.recycle()
                                    original.recycle()
                                }
                            }.onFailure { android.util.Log.w("FabScan", "Comprimi: immagine $name non ricodificata", it) }
                        }
                    }
                }
                onProgress(index + 1)
            }
            return saveTo(workDir, doc, "compress")
        }
    }

    /** Legge l'immagine già ridotta di [sub]: i JPEG con BitmapFactory (inSampleSize), gli altri con PdfBox. */
    private fun decodeSubsampled(image: PDImageXObject, sub: Int): Bitmap? {
        if (image.suffix == "jpg") {
            val stop = listOf(com.tom_roush.pdfbox.cos.COSName.DCT_DECODE.name)
            return image.createInputStream(stop).use { input ->
                android.graphics.BitmapFactory.decodeStream(
                    input, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sub }
                )
            }
        }
        return image.getImage(android.graphics.Rect(0, 0, image.width, image.height), sub)
    }

    fun crop(workDir: File, input: File, rects: Map<Int, CropRect>): File {
        load(input).use { doc ->
            rects.forEach { (index, rect) ->
                require(index in 0 until doc.numberOfPages) { "Pagina ${index + 1} inesistente nel documento" }
                val page = doc.getPage(index)
                val mediaBox = page.mediaBox
                val box = rect.toPdfBox(mediaBox.width, mediaBox.height)
                val pdRect = PDRectangle(
                    mediaBox.lowerLeftX + box.x,
                    mediaBox.lowerLeftY + box.y,
                    box.width,
                    box.height,
                )
                page.cropBox = pdRect
                page.mediaBox = pdRect
            }
            return saveTo(workDir, doc, "crop")
        }
    }

    fun toJpegs(input: File, baseName: String, dpi: Int, outDir: File, onProgress: (Int) -> Unit = {}): List<File> {
        require(dpi > 0) { "Risoluzione non valida" }
        outDir.mkdirs()
        val base = baseName.filterNot { it in "/\\:*?\"<>|" || it.isISOControl() }.trim().ifEmpty { "Documento" }
        ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                return (0 until renderer.pageCount).map { index ->
                    renderer.openPage(index).use { page ->
                        val width = maxOf(1, (page.width * dpi / 72.0).roundToInt())
                        val height = maxOf(1, (page.height * dpi / 72.0).roundToInt())
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        try {
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val number = String.format(Locale.ROOT, "%02d", index + 1)
                            val file = File(outDir, "$base - pagina $number.jpg")
                            FileOutputStream(file).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                            }
                            onProgress(index + 1)
                            file
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
    }

    /** Esito dell'OCR: il nuovo file, le pagine lette e quelle lasciate com'erano perché avevano già testo. */
    data class OcrOutcome(val file: File, val ocrPages: Int, val skippedPages: Int)

    /**
     * Aggiunge un livello di testo invisibile alle pagine che sono solo immagini. Le pagine restano quelle
     * originali (nessuna ricodifica: qualità e peso invariati); le pagine con testo già selezionabile non si toccano.
     */
    fun ocr(ctx: Context, input: File, onProgress: (Int) -> Unit = {}): OcrOutcome {
        val workDir = File(ctx.cacheDir, "work")
        load(input).use { doc ->
            ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    OcrSession().use { ocr ->
                        var found = 0
                        var skipped = 0
                        var scanned = 0
                        for (index in 0 until doc.numberOfPages) {
                            if (hasText(doc, index)) {
                                skipped++
                                onProgress(index + 1)
                                continue
                            }
                            scanned++
                            renderer.openPage(index).use { page ->
                                val scale = minOf(2500.0 / max(page.width, page.height), 300.0 / 72.0)
                                val width = max(1, (page.width * scale).roundToInt())
                                val height = max(1, (page.height * scale).roundToInt())
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(Color.WHITE)
                                try {
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val lines = ocr.lines(bitmap)
                                    val pdPage = doc.getPage(index)
                                    val rotation = ((pdPage.rotation % 360) + 360) % 360
                                    val rawW = pdPage.mediaBox.width
                                    val rawH = pdPage.mediaBox.height
                                    // Dimensioni della pagina come la si vede (con la rotazione applicata).
                                    val shownW = if (rotation == 90 || rotation == 270) rawH else rawW
                                    val shownH = if (rotation == 90 || rotation == 270) rawW else rawH
                                    PDPageContentStream(
                                        doc, pdPage, PDPageContentStream.AppendMode.APPEND, true, true
                                    ).use { cs ->
                                        toShownSpace(cs, rotation, rawW, rawH)
                                        for (line in lines) {
                                            val text = PdfText.sanitize(line.text)
                                            if (text.isBlank()) continue
                                            val box = line.box
                                            val p = OcrMapping.place(
                                                box.left, box.top, box.right, box.bottom,
                                                width, height,
                                                shownW, shownH,
                                                PdfText.widthAtSize1(text),
                                            )
                                            if (p.fontSize <= 0f) continue
                                            cs.beginText()
                                            cs.setRenderingMode(RenderingMode.NEITHER)
                                            cs.setFont(PDType1Font.HELVETICA, p.fontSize)
                                            cs.setHorizontalScaling(p.horizontalScaling)
                                            cs.newLineAtOffset(p.x, p.y)
                                            cs.showText(text)
                                            cs.endText()
                                            found++
                                        }
                                    }
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                            onProgress(index + 1)
                        }
                        check(scanned > 0) { "Questo PDF ha già testo selezionabile: l'OCR non serve" }
                        check(found > 0) { "Nessun testo riconosciuto" }
                        return OcrOutcome(saveTo(workDir, doc, "ocr"), scanned, skipped)
                    }
                }
            }
        }
    }

    /** Vero se la pagina ha già testo selezionabile (almeno 20 caratteri visibili). */
    private fun hasText(doc: PDDocument, index: Int): Boolean = runCatching {
        val stripper = PDFTextStripper()
        stripper.startPage = index + 1
        stripper.endPage = index + 1
        stripper.getText(doc).count { !it.isWhitespace() } >= MIN_TEXT_CHARS
    }.getOrDefault(false)

    private const val MIN_TEXT_CHARS = 20

    /** Porta le coordinate "come la pagina è mostrata" nello spazio originale della pagina (vedi [applyEdits]). */
    private fun toShownSpace(cs: PDPageContentStream, rotation: Int, w: Float, h: Float) {
        when (rotation) {
            90 -> cs.transform(Matrix.getRotateInstance(Math.toRadians(90.0), w, 0f))
            180 -> cs.transform(Matrix.getRotateInstance(Math.toRadians(180.0), w, h))
            270 -> cs.transform(Matrix.getRotateInstance(Math.toRadians(270.0), 0f, h))
        }
    }

    fun applyEdits(
        workDir: File,
        input: File,
        edits: Map<Int, List<Ann>>,
        onProgress: (Int) -> Unit = {},
    ): File {
        load(input).use { doc ->
            edits.keys.forEach { index ->
                require(index in 0 until doc.numberOfPages) {
                    "Pagina ${index + 1} inesistente nel documento"
                }
            }
            for (index in 0 until doc.numberOfPages) {
                val anns = edits[index].orEmpty()
                if (anns.isNotEmpty()) {
                    val page = doc.getPage(index)
                    val rotation = ((page.rotation % 360) + 360) % 360
                    val w = page.mediaBox.width
                    val h = page.mediaBox.height
                    dropAnnotationsUnderRedactions(page, anns, rotation, w, h)
                    PDPageContentStream(
                        doc, page, PDPageContentStream.AppendMode.APPEND, true, true
                    ).use { cs ->
                        // Gli oggetti sono nello spazio della pagina mostrata: questa
                        // trasformazione li riporta nello spazio pagina originale.
                        toShownSpace(cs, rotation, w, h)
                        anns.forEach { ann -> drawAnn(cs, doc, ann) }
                    }
                }
                onProgress(index + 1)
            }
            val edited = saveTo(workDir, doc, "edit")
            val redacted = edits.filterValues { anns -> anns.any { it is RectAnn } }.keys
            if (redacted.isEmpty()) return edited
            return try {
                flattenPages(workDir, edited, redacted)
            } finally {
                edited.delete()
            }
        }
    }

    /**
     * Oscuramento: le annotazioni del PDF (note, timbri, campi compilati) vengono disegnate da Android sopra il
     * contenuto, quindi un riquadro bianco non le coprirebbe. Quelle che toccano un riquadro si tolgono prima.
     * Un'annotazione senza area nota viene tolta per prudenza.
     */
    private fun dropAnnotationsUnderRedactions(page: PDPage, anns: List<Ann>, rotation: Int, w: Float, h: Float) {
        val boxes = anns.filterIsInstance<RectAnn>()
            .map { RedactionGeometry.shownToPage(it.x, it.y, it.width, it.height, rotation, w, h) }
        if (boxes.isEmpty()) return
        val current = page.annotations
        if (current.isEmpty()) return
        val kept = current.filter { annotation ->
            val rect = annotation.rectangle ?: return@filter false
            val area = floatArrayOf(rect.lowerLeftX, rect.lowerLeftY, rect.upperRightX, rect.upperRightY)
            boxes.none { RedactionGeometry.touches(it, area) }
        }
        if (kept.size != current.size) page.annotations = kept
    }

    /**
     * Oscuramento vero: le pagine con un riquadro diventano un'immagine (come si vedono, riquadro compreso),
     * così il testo coperto non esiste più nel file e non si può copiare. Le altre pagine restano com'erano.
     */
    private fun flattenPages(workDir: File, edited: File, pageIndexes: Set<Int>): File {
        load(edited).use { src ->
            ParcelFileDescriptor.open(edited, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    PDDocument().use { out ->
                        out.documentInformation.title = src.documentInformation?.title
                        for (index in 0 until src.numberOfPages) {
                            if (index !in pageIndexes) {
                                out.addPage(PDPage(cloneDictionary(src.getPage(index).cosObject)))
                                continue
                            }
                            renderer.openPage(index).use { page ->
                                val scale = minOf(FLATTEN_MAX_SIDE_PX.toDouble() / max(page.width, page.height), FLATTEN_DPI / 72.0)
                                val width = max(1, (page.width * scale).roundToInt())
                                val height = max(1, (page.height * scale).roundToInt())
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(Color.WHITE)
                                try {
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    val newPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                                    out.addPage(newPage)
                                    val jpeg = JPEGFactory.createFromImage(out, bitmap, 0.85f)
                                    PDPageContentStream(out, newPage).use { cs ->
                                        cs.drawImage(jpeg, 0f, 0f, page.width.toFloat(), page.height.toFloat())
                                    }
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }
                        return saveTo(workDir, out, "edit")
                    }
                }
            }
        }
    }

    private const val FLATTEN_DPI = 200.0
    private const val FLATTEN_MAX_SIDE_PX = 3200

    /**
     * Apre un PDF per l'importazione. Se è protetto lo apre con [password] e ne restituisce una copia
     * senza protezione (nell'archivio i PDF non restano cifrati: Android non saprebbe mostrarli).
     * Un PDF con sola limitazione dei permessi (nessuna password per aprirlo) si sblocca da solo.
     * @throws PdfPasswordException se serve la password o è sbagliata
     */
    fun unlockForImport(workDir: File, input: File, password: String?): File {
        val doc = try {
            PDDocument.load(input, password ?: "")
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordException(wrong = password != null)
        } catch (e: Exception) {
            throw PdfOpenException("file illeggibile o rovinato")
        }
        doc.use {
            if (!it.isEncrypted) return input
            it.isAllSecurityToBeRemoved = true
            return saveTo(workDir, it, "unlocked")
        }
    }

    /** Protegge il PDF con una password per aprirlo (AES). La password dei permessi è casuale e non viene salvata. */
    fun protect(workDir: File, input: File, password: String): File {
        require(password.isNotEmpty()) { "Scrivi una password" }
        load(input).use { doc ->
            val owner = UUID.randomUUID().toString() + UUID.randomUUID().toString()
            val policy = StandardProtectionPolicy(owner, password, AccessPermission())
            policy.encryptionKeyLength = 256
            policy.isPreferAES = true
            doc.protect(policy)
            return saveTo(workDir, doc, "protected")
        }
    }

    private fun drawAnn(cs: PDPageContentStream, doc: PDDocument, ann: Ann) {
        when (ann) {
            is TextAnn -> {
                cs.setNonStrokingColor(
                    Color.red(ann.color) / 255f,
                    Color.green(ann.color) / 255f,
                    Color.blue(ann.color) / 255f,
                )
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, ann.size)
                cs.newLineAtOffset(ann.x, ann.y)
                cs.showText(PdfText.sanitize(ann.text))
                cs.endText()
            }
            is InkAnn -> {
                if (ann.points.size < 2) return
                cs.saveGraphicsState()
                if (ann.highlighter) {
                    val gs = PDExtendedGraphicsState()
                    gs.strokingAlphaConstant = 0.4f
                    cs.setGraphicsStateParameters(gs)
                }
                cs.setStrokingColor(
                    Color.red(ann.color) / 255f,
                    Color.green(ann.color) / 255f,
                    Color.blue(ann.color) / 255f,
                )
                cs.setLineWidth(ann.width)
                cs.setLineCapStyle(1)
                cs.setLineJoinStyle(1)
                cs.moveTo(ann.points[0].x, ann.points[0].y)
                ann.points.drop(1).forEach { cs.lineTo(it.x, it.y) }
                cs.stroke()
                cs.restoreGraphicsState()
            }
            is RectAnn -> {
                cs.setNonStrokingColor(1f, 1f, 1f)
                cs.addRect(ann.x, ann.y, ann.width, ann.height)
                cs.fill()
            }
            is ImageAnn -> {
                val image = LosslessFactory.createFromImage(doc, ann.bitmap)
                cs.drawImage(image, ann.x, ann.y, ann.width, ann.height)
            }
            is SignatureAnn -> {
                val image = LosslessFactory.createFromImage(doc, ann.bitmap)
                cs.drawImage(image, ann.x, ann.y, ann.width, ann.height)
            }
        }
    }

    internal fun load(input: File): PDDocument {
        try {
            val doc = PDDocument.load(input)
            if (doc.isEncrypted) {
                doc.close()
                throw PdfPasswordException(wrong = false)
            }
            return doc
        } catch (e: PdfOpenException) {
            throw e
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordException(wrong = false)
        } catch (e: Exception) {
            throw PdfOpenException("file illeggibile o rovinato")
        }
    }

    // Copia superficiale del dizionario pagina: ogni pagina del risultato ha /Rotate e /Parent
    // propri, mentre flussi e risorse restano condivisi con il documento sorgente (aperto).
    private fun cloneDictionary(dict: COSDictionary): COSDictionary {
        val copy = COSDictionary()
        dict.entrySet().forEach { copy.setItem(it.key, it.value) }
        return copy
    }

    private fun saveTo(workDir: File, doc: PDDocument, prefix: String): File {
        workDir.mkdirs()
        val file = File(workDir, "$prefix-${UUID.randomUUID()}.pdf")
        doc.save(file)
        return file
    }
}
