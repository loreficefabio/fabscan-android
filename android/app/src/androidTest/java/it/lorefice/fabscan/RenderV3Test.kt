package it.lorefice.fabscan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import it.lorefice.fabscan.android.IdCard
import it.lorefice.fabscan.android.Renderer
import it.lorefice.fabscan.core.Adjust
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.Filter
import it.lorefice.fabscan.core.IdCardSize
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Prove sul telefono di: PDF a 1 bit per il bianco e nero, filtro Colori/regolazioni, foglio del documento d'identità. */
@RunWith(AndroidJUnit4::class)
class RenderV3Test {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File
    private lateinit var store: ArchiveStore

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        dir = File(context.cacheDir, "render-v3-${UUID.randomUUID()}").apply { mkdirs() }
        store = ArchiveStore(File(dir, "archive"))
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    /** Foglio crema con ombra a sinistra e righe di testo nero, come una foto di un documento. */
    private fun photoOfSheet(): File {
        val w = 1240
        val h = 1754
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        for (x in 0 until w step 8) {
            val shade = 150 + 90 * x / w
            paint.color = Color.rgb(shade, shade - 6, shade - 22)
            canvas.drawRect(x.toFloat(), 0f, x + 8f, h.toFloat(), paint)
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(25, 25, 30); textSize = 46f }
        for (line in 0 until 30) canvas.drawText("Riga di testo del documento numero ${line + 1} FabScan", 90f, 120f + line * 52f, text)
        val file = File(dir, "sheet-${UUID.randomUUID()}.jpg")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bitmap.recycle()
        return file
    }

    private fun firstImage(pdf: ByteArray): PDImageXObject = PDDocument.load(pdf).use { doc ->
        val res = doc.getPage(0).resources
        res.xObjectNames.map { res.getXObject(it) }.filterIsInstance<PDImageXObject>().first().also {
            // l'immagine resta valida anche dopo la chiusura: servono solo dimensioni e profondità
            assertTrue(it.width > 0)
        }
    }

    private fun build(filter: Filter, adjust: Adjust = Adjust()): ByteArray {
        val created = store.create(listOf(photoOfSheet()), "Prova")
        val doc = store.save(created.copy(filter = filter, adjust = adjust))
        val out = ByteArrayOutputStream()
        runBlocking { Renderer(store).buildPdf(doc, out) }
        return out.toByteArray()
    }

    private fun renderFirstPage(pdf: ByteArray): Bitmap {
        val file = File(dir, "out-${UUID.randomUUID()}.pdf").apply { writeBytes(pdf) }
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bitmap
                }
            }
        }
    }

    @Test
    fun blackAndWhitePdfIsOneBitAndSmall() {
        val pdf = build(Filter.BW)
        val image = firstImage(pdf)
        assertEquals(1, image.bitsPerComponent)
        // un foglio A4 di testo a 250 dpi in bianco e nero sta ampiamente sotto i 300 KB
        assertTrue("PDF da ${pdf.size} byte", pdf.size < 300_000)
        val bitmap = renderFirstPage(pdf)
        var dark = 0
        var light = 0
        for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) {
            if (Color.red(bitmap.getPixel(x, y)) < 100) dark++ else light++
        }
        bitmap.recycle()
        assertTrue("testo visibile: $dark scuri su ${dark + light}", dark > 200)
        assertTrue("sfondo bianco nonostante l'ombra", light > dark * 5)
    }

    @Test
    fun colorFilterWhitensThePaper() {
        val bitmap = renderFirstPage(build(Filter.COLOR))
        // angolo in alto a sinistra: nel foglio di prova è la zona in ombra, senza testo
        val p = bitmap.getPixel(bitmap.width / 40, bitmap.height / 60)
        bitmap.recycle()
        assertTrue("carta schiarita: rosso=${Color.red(p)}", Color.red(p) >= 225)
    }

    @Test
    fun brightnessAdjustmentChangesTheOutput() {
        val plain = renderFirstPage(build(Filter.GREY))
        val bright = renderFirstPage(build(Filter.GREY, Adjust(brightness = 60)))
        val a = Color.red(plain.getPixel(plain.width / 40, plain.height / 60))
        val b = Color.red(bright.getPixel(bright.width / 40, bright.height / 60))
        plain.recycle()
        bright.recycle()
        assertTrue("luminosità: $a -> $b", b > a + 20)
    }

    @Test
    fun idCardSheetIsA4WithCardsOnWhite() {
        val front = photoOfSheet()
        val back = photoOfSheet()
        val file = IdCard.compose(context, front, back, IdCardSize.REALE)
        try {
            val sheet = BitmapFactory.decodeFile(file.absolutePath)
            assertEquals(1654, sheet.width)
            assertEquals(2339, sheet.height)
            val corner = sheet.getPixel(5, 5)
            assertTrue("angolo bianco", Color.red(corner) >= 250 && Color.green(corner) >= 250 && Color.blue(corner) >= 250)
            // al centro del riquadro del fronte c'è l'immagine (non bianco)
            val box = it.lorefice.fabscan.core.IdCardLayout.boxes(200, IdCardSize.REALE, true)[0]
            val centre = sheet.getPixel(box.x + box.w / 2, box.y + box.h / 2)
            assertTrue("fronte presente", Color.red(centre) < 250 || Color.green(centre) < 250)
            sheet.recycle()
        } finally {
            file.delete()
        }
    }

    @Test
    fun passportSheetHasOneLargeBoxOnA4() {
        val page = photoOfSheet()
        val file = IdCard.compose(context, page, null, IdCardSize.REALE, it.lorefice.fabscan.core.IdCardType.PASSAPORTO)
        try {
            val sheet = BitmapFactory.decodeFile(file.absolutePath)
            assertEquals(1654, sheet.width)
            assertEquals(2339, sheet.height)
            val box = it.lorefice.fabscan.core.IdCardLayout.boxes(
                200, IdCardSize.REALE, false, it.lorefice.fabscan.core.IdCardType.PASSAPORTO
            )[0]
            // 125 mm a 200 dpi: circa 984 pixel di larghezza
            assertTrue(box.w in 980..988)
            val centre = sheet.getPixel(box.x + box.w / 2, box.y + box.h / 2)
            assertTrue("pagina presente", Color.red(centre) < 250 || Color.green(centre) < 250)
            val below = sheet.getPixel(sheet.width / 2, box.y + box.h + 60)
            assertTrue("sotto è bianco (nessun retro)", Color.red(below) >= 250 && Color.green(below) >= 250)
            sheet.recycle()
        } finally {
            file.delete()
        }
    }
}
