package it.lorefice.fabscan.ui

import android.app.UiModeManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import it.lorefice.fabscan.MainActivity
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.Renderer
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.ScanDocument
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class UiScreensTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val archiveRoot get() = File(context.filesDir, "archive")
    private val seedDir get() = File(context.cacheDir, "ux-seed")

    private lateinit var bolletta: ScanDocument
    private lateinit var contratto: ScanDocument
    private lateinit var ricevuta: ScanDocument

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        archiveRoot.deleteRecursively()
    }

    @After
    fun tearDown() {
        archiveRoot.deleteRecursively()
        seedDir.deleteRecursively()
        File(context.filesDir, "signatures").deleteRecursively()
    }

    // La rule avvia l'activity prima di @Before: per farle leggere l'archivio appena
    // preparato si scarta il vecchio ViewModel e si ricrea l'activity.
    private fun reloadArchive() {
        composeRule.activityRule.scenario.onActivity { it.viewModelStore.clear() }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("fab_scan")).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodes(hasText("Nessun documento")).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    private fun seedArchive() {
        archiveRoot.deleteRecursively()
        archiveRoot.mkdirs()
        File(context.filesDir, "signatures").deleteRecursively()
        var tick = 0L
        val base = System.currentTimeMillis() - 10 * 60_000L
        val store = ArchiveStore(archiveRoot) { base + tick++ * 60_000L }
        val renderer = Renderer(store)
        seedDir.deleteRecursively()
        seedDir.mkdirs()

        ricevuta = store.create(
            listOf(scanPage(600, 1800, "Ricevuta farmacia")),
            "Ricevuta farmacia",
        )
        runBlocking { renderer.writeThumb(ricevuta) }

        val pdf = makeContrattoPdf()
        contratto = store.createPdf(pdf, "Contratto affitto", 8)
        runBlocking {
            val thumb = PdfOps.renderPage(store.pdfFile(contratto), 0, 360)
            try {
                FileOutputStream(store.thumbFile(contratto)).use {
                    thumb.compress(Bitmap.CompressFormat.JPEG, 80, it)
                }
            } finally {
                thumb.recycle()
            }
        }

        bolletta = store.create(
            (1..3).map { scanPage(1240, 1754, "Bolletta luce novembre $it") },
            "Bolletta luce novembre",
        )
        runBlocking { renderer.writeThumb(bolletta) }
    }

    private fun scanPage(width: Int, height: Int, title: String): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        paint.textSize = width / 16f
        canvas.drawText(title, width * 0.06f, height * 0.07f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        val lines = 18
        for (i in 1..lines) {
            val y = height * (0.12f + 0.8f * i / lines)
            val right = if (i % 4 == 0) width * 0.6f else width * 0.94f
            canvas.drawLine(width * 0.06f, y, right, y, paint)
        }
        val file = File(seedDir, "page-${UUID.randomUUID()}.jpg")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return file
    }

    private fun makeContrattoPdf(): File {
        val file = File(seedDir, "contratto.pdf")
        PDDocument().use { doc ->
            repeat(8) { i ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 22f)
                    cs.newLineAtOffset(72f, 760f)
                    cs.showText("Contratto di affitto")
                    cs.endText()
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.newLineAtOffset(72f, 720f)
                    cs.showText("Pagina ${i + 1} di 8")
                    cs.endText()
                    for (r in 0 until 20) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 11f)
                        cs.newLineAtOffset(72f, 680f - r * 18f)
                        cs.showText("Clausola ${r + 1}: testo di esempio del contratto di affitto.")
                        cs.endText()
                    }
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun settle() {
        repeat(2) {
            composeRule.mainClock.advanceTimeBy(800)
            composeRule.waitForIdle()
        }
    }

    private fun photo(name: String) {
        settle()
        composeRule.mainClock.advanceTimeBy(1000)
        composeRule.waitForIdle()
        // Lo screenshot di sistema cattura anche dialog, popup e bottom sheet
        // (finestre separate): mostra esattamente ciò che vede l'utente.
        val bitmap = requireNotNull(
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        )
        val dir = requireNotNull(context.getExternalFilesDir("ux"))
        FileOutputStream(File(dir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    private fun waitPageRendered(label: String, timeoutMs: Long = 10_000) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openDocument(doc: ScanDocument) {
        composeRule.onNodeWithTag("doc_card_${doc.id}").performClick()
        settle()
    }

    private fun openToolFromTab(toolId: String) {
        composeRule.onNodeWithTag("nav_tools").performClick()
        settle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("tool_card_$toolId"))
        composeRule.onNodeWithTag("tool_card_$toolId").performClick()
        settle()
    }

    private fun openToolForContratto(toolId: String) {
        openToolFromTab(toolId)
        composeRule.onNodeWithText("Scegli documento").assertIsDisplayed()
        composeRule.onNodeWithTag("picker_card_${contratto.id}").performClick()
        settle()
    }

    private fun topOf(tag: String): Float =
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun t01_emptyArchive() {
        reloadArchive()
        composeRule.onNodeWithText("Nessun documento").assertIsDisplayed()
        composeRule.onNodeWithText("Immagini in PDF").assertIsDisplayed()
        // un solo pulsante per la scansione: il menu a tendina del pulsante "Scansiona"
        composeRule.onNodeWithTag("fab_scan").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_quick").assertDoesNotExist()
        photo("01_archivio_vuoto")
    }

    @Test
    fun t02_archiveWithThreeDocuments() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithText("Bolletta luce novembre").assertIsDisplayed()
        composeRule.onNodeWithText("Contratto affitto").assertIsDisplayed()
        composeRule.onNodeWithText("Ricevuta farmacia").assertIsDisplayed()
        assertTrue(
            "atteso il documento più recente in alto",
            topOf("doc_card_${bolletta.id}") < topOf("doc_card_${contratto.id}") &&
                topOf("doc_card_${contratto.id}") < topOf("doc_card_${ricevuta.id}"),
        )
        composeRule.onNodeWithText("PDF").assertIsDisplayed()
        composeRule.onAllNodesWithText("Scansione").assertCountEquals(2)
        composeRule.onNodeWithTag("fab_scan").assertIsDisplayed()
        photo("02_archivio")
    }

    @Test
    fun t03_documentMenu() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithTag("doc_menu_${bolletta.id}").performClick()
        settle()
        listOf("Rinomina", "Condividi", "Salva", "Sposta nel cestino").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        photo("03_menu_documento")
    }

    @Test
    fun t04_renameDocument() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithTag("doc_menu_${bolletta.id}").performClick()
        settle()
        composeRule.onNodeWithText("Rinomina").performClick()
        settle()
        composeRule.onNodeWithText("Rinomina documento").assertIsDisplayed()
        composeRule.onNodeWithTag("rename_field").performTextReplacement("Bolletta gas")
        photo("04_rinomina")
        composeRule.onNodeWithText("Salva").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Bolletta gas")).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
        composeRule.onNodeWithText("Bolletta gas").assertIsDisplayed()
        composeRule.onNodeWithText("Bolletta luce novembre").assertDoesNotExist()
    }

    @Test
    fun t05_scanDocument() {
        seedArchive()
        reloadArchive()
        openDocument(bolletta)
        composeRule.onNodeWithTag("filter_chip_original").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_grey").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_bw").assertIsDisplayed()
        composeRule.waitUntil(10_000) {
            (1..3).all { n ->
                composeRule.onAllNodes(hasContentDescription("Pagina $n"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        composeRule.onNodeWithText("Aggiungi pagine").assertExists()
        composeRule.onNodeWithTag("add_pages_tile").assertExists()
        composeRule.onNodeWithTag("doc_action_save").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_action_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_action_share").assertIsDisplayed()
        photo("05_documento_scansione")
        composeRule.onNodeWithTag("filter_chip_grey").performClick()
        composeRule.waitUntil(5_000) {
            runCatching { composeRule.onNodeWithTag("filter_chip_grey").assertIsSelected() }.isSuccess
        }
        settle()
        composeRule.onNodeWithTag("filter_chip_grey").assertIsSelected()
        composeRule.onNodeWithTag("filter_chip_bw").assertIsNotSelected()
    }

    @Test
    fun t06_documentToolsPanel() {
        seedArchive()
        reloadArchive()
        openDocument(bolletta)
        composeRule.onNodeWithTag("doc_action_tools").performClick()
        settle()
        // Il pannello è una LazyColumn: i gruppi fuori schermo non sono composti,
        // quindi scorro fino a ciascuno prima di verificarne l'esistenza.
        listOf("PAGINE", "MIGLIORA", "FIRMA E MODIFICA", "ESPORTA").forEach {
            composeRule.onNodeWithTag("document_tools_list").performScrollToNode(hasText(it))
            composeRule.onNodeWithText(it).assertExists()
        }
        composeRule.onNodeWithTag("document_tools_list").performScrollToIndex(0)
        settle()
        photo("06_pannello_strumenti")
    }

    @Test
    fun t07_pdfDocument() {
        seedArchive()
        reloadArchive()
        openDocument(contratto)
        composeRule.onNodeWithText("Originale").assertDoesNotExist()
        composeRule.onNodeWithText("Grigi").assertDoesNotExist()
        composeRule.onNodeWithTag("filter_chip_bw").assertDoesNotExist()
        waitPageRendered("Pagina 1")
        composeRule.onNode(hasScrollAction()).performScrollToIndex(7)
        waitPageRendered("Pagina 8")
        composeRule.onNodeWithContentDescription("Pagina 8").assertExists()
        composeRule.onNodeWithContentDescription("Pagina 9").assertDoesNotExist()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(0)
        waitPageRendered("Pagina 1")
        photo("07_documento_pdf")
    }

    @Test
    fun t08_toolsTab() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithTag("nav_tools").performClick()
        settle()
        listOf("CREA" to "scan", "LAVORA SUI PDF" to "merge", "ESPORTA" to "pdf_jpg")
            .forEach { (label, firstTool) ->
                composeRule.onNode(hasScrollAction())
                    .performScrollToNode(hasTestTag("tool_card_$firstTool"))
                composeRule.onNodeWithText(label).assertExists()
            }
        allTools.forEach { tool ->
            composeRule.onNode(hasScrollAction())
                .performScrollToNode(hasTestTag("tool_card_${tool.id}"))
            composeRule.onNodeWithTag("tool_card_${tool.id}").assertExists()
        }
        composeRule.onNodeWithText("in arrivo").assertDoesNotExist()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("tool_card_scan"))
        composeRule.onNodeWithText("in arrivo").assertDoesNotExist()
        photo("08_strumenti")
    }

    @Test
    fun t09_compressPickerAndScreen() {
        seedArchive()
        reloadArchive()
        openToolFromTab("compress")
        composeRule.onNodeWithText("Scegli documento").assertIsDisplayed()
        composeRule.onNodeWithTag("picker_card_${bolletta.id}").assertExists()
        composeRule.onNodeWithTag("picker_card_${contratto.id}").assertExists()
        composeRule.onNodeWithTag("picker_card_${ricevuta.id}").assertExists()
        photo("09_selettore_documento")
        composeRule.onNodeWithTag("picker_card_${contratto.id}").performClick()
        settle()
        composeRule.onNodeWithText("Quanto comprimere?").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_doc_header").assertIsDisplayed()
        composeRule.onNodeWithText("Contratto affitto").assertIsDisplayed()
        listOf("Leggera", "Media", "Forte").forEach {
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeRule.onNode(hasText("Comprimi") and hasClickAction()).assertIsDisplayed()
        // Il contratto è quasi solo testo: la stima deve dirlo, non mostrare numeri.
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("poco effetto su questo documento"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        photo("10_comprimi")
    }

    @Test
    fun t10_organizeScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("organize")
        waitPageRendered("Pagina 1")
        composeRule.onNodeWithText("Salva come nuovo documento").assertIsDisplayed()
        listOf("Sinistra", "Destra", "Duplica", "Elimina", "Tutte").forEach {
            composeRule.onNodeWithText(it).assertExists()
        }
        photo("11_organizza")
    }

    @Test
    fun t11_rotateScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("rotate")
        composeRule.onNodeWithText("Quali pagine?").assertIsDisplayed()
        composeRule.onNodeWithText("Angolo").assertIsDisplayed()
        listOf("Tutte le pagine", "90°", "180°", "270°").forEach {
            composeRule.onNodeWithText(it).assertExists()
        }
        composeRule.onNode(hasText("Ruota") and hasClickAction()).assertIsDisplayed()
        photo("12_ruota")
    }

    @Test
    fun t12_splitScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("split")
        composeRule.onNodeWithText("Come dividere?").assertIsDisplayed()
        listOf("Per intervalli", "Ogni pagina", "Ogni N pagine").forEach {
            composeRule.onNodeWithText(it).assertExists()
        }
        composeRule.onNodeWithText("Nessuna pagina indicata").assertDoesNotExist()
        composeRule.onNodeWithText("Esempio: 1-3, 5, 9-").assertIsDisplayed()
        composeRule.onNode(hasText("Dividi") and hasClickAction()).assertIsDisplayed()
        photo("13_dividi")
    }

    @Test
    fun t13_cropScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("crop")
        composeRule.onNodeWithText("Pagina 1 di 8").assertIsDisplayed()
        composeRule.onNodeWithText("Applica a tutte le pagine").assertIsDisplayed()
        composeRule.onNode(hasText("Ritaglia") and hasClickAction()).assertIsDisplayed()
        waitPageRendered("Pagina 1")
        photo("14_ritaglia")
    }

    @Test
    fun t14_ocrScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("ocr")
        composeRule.onNodeWithText("Avvia OCR").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Rende il testo selezionabile e cercabile. Le pagine restano identiche all'originale", substring = true,
        ).assertExists()
        photo("15_ocr")
    }

    @Test
    fun t15_pdfToJpgScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("pdf_jpg")
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("Qualità")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Qualità").assertIsDisplayed()
        listOf("Normale (150 dpi)", "Alta (220 dpi)").forEach {
            composeRule.onNodeWithText(it).assertExists()
        }
        composeRule.onNodeWithText("Salva in una cartella").assertIsDisplayed()
        photo("16_pdf_jpg")
    }

    @Test
    fun t16_markdownScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("pdf_markdown")
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodes(hasText("Copia") and isEnabled())
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Contratto di affitto", substring = true).assertExists()
        photo("17_markdown")
    }

    @Test
    fun t17_editScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("modifica")
        waitPageRendered("Pagina 1")
        composeRule.onNodeWithText("1 / 8").assertIsDisplayed()
        // Tutti gli strumenti devono essere visibili senza scorrere.
        listOf("Seleziona", "Testo", "Evidenzia", "Penna", "Oscura", "Immagine", "Firma")
            .forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        photo("18_modifica")
    }

    @Test
    fun t18_signatureScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("firma")
        waitPageRendered("Pagina 1")
        composeRule.onNodeWithText("Le tue firme").assertExists()
        composeRule.onNodeWithText("Nuova firma").assertIsDisplayed()
        composeRule.onNodeWithText("Nessuna firma salvata. Creane una con «Nuova firma».")
            .assertExists()
        settle()
        photo("19_firma")
    }

    @Test
    fun t19_mergeScreen() {
        seedArchive()
        reloadArchive()
        openToolFromTab("merge")
        composeRule.onNodeWithText("Scegli dall'archivio").assertIsDisplayed()
        composeRule.onNodeWithTag("merge_card_${bolletta.id}").performClick()
        composeRule.onNodeWithTag("merge_card_${contratto.id}").performClick()
        settle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Ordine di unione"))
        composeRule.onNodeWithText("Ordine di unione").assertIsDisplayed()
        composeRule.onNodeWithText("Unisci (2)").assertIsDisplayed()
        photo("20_unisci")
    }

    @Test
    fun t20_darkThemeArchive() {
        Assume.assumeTrue(Build.VERSION.SDK_INT >= 31)
        seedArchive()
        reloadArchive()
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_YES)
        try {
            composeRule.waitUntil(15_000) {
                val roots = composeRule.onAllNodes(isRoot()).fetchSemanticsNodes()
                if (roots.isEmpty()) return@waitUntil false
                val bitmap = composeRule.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
                val dark = Color.red(bitmap.getPixel(bitmap.width / 2, bitmap.height / 10)) < 100
                bitmap.recycle()
                dark
            }
            composeRule.onNodeWithText("Bolletta luce novembre").assertIsDisplayed()
            composeRule.onNodeWithTag("fab_scan").assertIsDisplayed()
            photo("21_tema_scuro")
        } finally {
            uiModeManager.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
            composeRule.waitForIdle()
        }
    }

    // ---- versione 1.1: cestino, copia di sicurezza, scansione rapida, documento d'identità, regolazioni, password

    @Test
    fun t21_settingsScreen() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithTag("archive_settings").performClick()
        settle()
        listOf("Copia di sicurezza", "Spazio occupato", "Cestino", "Informazioni").forEach {
            composeRule.onNodeWithText(it).assertExists()
        }
        composeRule.onNodeWithTag("backup_export").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_import").assertIsDisplayed()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("storage_total")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("storage_total").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("about_version"))
        composeRule.onNodeWithTag("about_version").assertIsDisplayed()
        photo("22_impostazioni")
    }

    @Test
    fun t22_trashAndUndo() {
        seedArchive()
        reloadArchive()
        // sposta nel cestino con conferma
        composeRule.onNodeWithTag("doc_menu_${ricevuta.id}").performClick()
        settle()
        composeRule.onNodeWithText("Sposta nel cestino").performClick()
        settle()
        composeRule.onNodeWithText("Sposta").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("doc_card_${ricevuta.id}")).fetchSemanticsNodes().isEmpty()
        }
        // annulla dalla barra in basso
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Annulla")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Annulla").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("doc_card_${ricevuta.id}")).fetchSemanticsNodes().isNotEmpty()
        }
        // di nuovo nel cestino, poi ripristino dalle impostazioni
        composeRule.onNodeWithTag("doc_menu_${ricevuta.id}").performClick()
        settle()
        composeRule.onNodeWithText("Sposta nel cestino").performClick()
        settle()
        composeRule.onNodeWithText("Sposta").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("doc_card_${ricevuta.id}")).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("archive_settings").performClick()
        settle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("trash_restore_${ricevuta.id}"))
        photo("23_cestino")
        composeRule.onNodeWithTag("trash_restore_${ricevuta.id}").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("trash_restore_${ricevuta.id}")).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun t23_newToolsAndIdCardDialog() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithTag("nav_tools").performClick()
        settle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("tool_card_quick_scan"))
        composeRule.onNodeWithText("Scansione rapida").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("tool_card_passport"))
        composeRule.onNodeWithTag("tool_card_passport").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("tool_card_idcard"))
        composeRule.onNodeWithTag("tool_card_idcard").performClick()
        settle()
        composeRule.onNodeWithText("Carta d'identità").assertIsDisplayed()
        composeRule.onNodeWithText("Tessera sanitaria").assertIsDisplayed()
        composeRule.onNodeWithText("Dimensione reale").assertIsDisplayed()
        composeRule.onNodeWithText("Fronte e retro").assertIsDisplayed()
        composeRule.onNodeWithTag("idcard_start").assertIsDisplayed()
        photo("24_documento_identita")
        composeRule.onNodeWithText("Annulla").performClick()
        settle()
        composeRule.onNodeWithText("Dimensione reale").assertDoesNotExist()
    }

    @Test
    fun t24_compressByTargetSize() {
        seedArchive()
        reloadArchive()
        openToolForContratto("compress")
        composeRule.onNodeWithTag("compress_mode_target").performClick()
        settle()
        composeRule.onNodeWithText("Quanto deve pesare al massimo?").assertIsDisplayed()
        composeRule.onNodeWithTag("compress_target_field").assertIsDisplayed()
        composeRule.onNodeWithTag("compress_target_field").performTextReplacement("0")
        composeRule.onNodeWithTag("compress_go").assertIsNotEnabled()
        composeRule.onNodeWithTag("compress_target_field").performTextReplacement("5")
        composeRule.onNodeWithTag("compress_go").assertIsEnabled()
        photo("25_comprimi_dimensione")
        // Il contratto di prova pesa pochi KB: è già sotto 5 MB.
        composeRule.onNodeWithTag("compress_go").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("è sotto il limite", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun t25_adjustPanelAndColorFilter() {
        seedArchive()
        reloadArchive()
        openDocument(bolletta)
        composeRule.onNodeWithTag("adjust_chip").performClick()
        settle()
        composeRule.onNodeWithTag("adjust_darkness").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_color").performScrollTo()
        composeRule.onNodeWithTag("filter_chip_color").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("adjust_brightness")).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
        composeRule.onNodeWithTag("adjust_brightness").assertIsDisplayed()
        composeRule.onNodeWithTag("adjust_contrast").assertIsDisplayed()
        photo("26_regola_filtro")
    }

    @Test
    fun t26_protectScreen() {
        seedArchive()
        reloadArchive()
        openToolForContratto("protect")
        composeRule.onNodeWithTag("protect_password").assertIsDisplayed()
        composeRule.onNodeWithTag("protect_go").assertIsNotEnabled()
        composeRule.onNodeWithTag("protect_password").performTextReplacement("prova-123")
        composeRule.onNodeWithTag("protect_confirm").performTextReplacement("diversa")
        composeRule.onNodeWithText("Le due password sono diverse").assertIsDisplayed()
        composeRule.onNodeWithTag("protect_go").assertIsNotEnabled()
        composeRule.onNodeWithTag("protect_confirm").performTextReplacement("prova-123")
        composeRule.onNodeWithTag("protect_go").assertIsEnabled()
        photo("27_proteggi")
    }

    @Test
    fun t27_scanMenuFromTheMainButton() {
        seedArchive()
        reloadArchive()
        composeRule.onNodeWithTag("fab_menu_normal").assertDoesNotExist()
        composeRule.onNodeWithTag("fab_scan").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("fab_menu_quick")).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
        listOf("Pagine normali", "Documento d'identità", "Passaporto", "Scansione rapida e condividi").forEach {
            composeRule.onNodeWithContentDescription(it).assertIsDisplayed()
        }
        // le voci stanno sopra il pulsante, nell'ordine richiesto
        assertTrue(topOf("fab_menu_normal") < topOf("fab_menu_id"))
        assertTrue(topOf("fab_menu_id") < topOf("fab_menu_passport"))
        assertTrue(topOf("fab_menu_passport") < topOf("fab_menu_quick"))
        assertTrue(topOf("fab_menu_quick") < topOf("fab_scan"))
        photo("28_menu_scansiona")
        // passaporto: solo la pagina dei dati, niente scelta di tipo né retro
        composeRule.onNodeWithTag("fab_menu_passport").performClick()
        settle()
        composeRule.onNodeWithText("Si scansiona la pagina con la foto e i dati", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Fronte e retro").assertDoesNotExist()
        composeRule.onNodeWithText("Tessera sanitaria").assertDoesNotExist()
        composeRule.onNodeWithText("Scansiona la pagina").assertIsDisplayed()
        photo("29_passaporto")
        composeRule.onNodeWithText("Annulla").performClick()
        settle()
        // il menu si è chiuso ed è di nuovo apribile; un tocco fuori lo chiude
        composeRule.onNodeWithTag("fab_menu_quick").assertDoesNotExist()
        composeRule.onNodeWithTag("fab_scan").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("fab_scrim")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fab_scrim").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("fab_menu_quick")).fetchSemanticsNodes().isEmpty()
        }
        // documento d'identità dal menu: scelta del tipo e fronte/retro
        composeRule.onNodeWithTag("fab_scan").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("fab_menu_id")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fab_menu_id").performClick()
        settle()
        composeRule.onNodeWithText("Tessera sanitaria").assertIsDisplayed()
        composeRule.onNodeWithText("Fronte e retro").assertIsDisplayed()
        composeRule.onNodeWithText("Passaporto").assertDoesNotExist()
    }
}
