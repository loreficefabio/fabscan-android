package it.lorefice.fabscan.ui.tools.edit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.view.ViewConfiguration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.Ann
import it.lorefice.fabscan.android.ImageAnn
import it.lorefice.fabscan.android.InkAnn
import it.lorefice.fabscan.android.PageInfo
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.android.RectAnn
import it.lorefice.fabscan.android.SignatureAnn
import it.lorefice.fabscan.android.TextAnn
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.PdfPoint
import it.lorefice.fabscan.core.PdfRect
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.core.ViewToPdf
import it.lorefice.fabscan.ui.AppViewModel
import it.lorefice.fabscan.ui.shimmer
import it.lorefice.fabscan.ui.tools.ToolChip
import it.lorefice.fabscan.ui.tools.ToolProgress
import it.lorefice.fabscan.ui.tools.rememberSourcePdf
import it.lorefice.fabscan.ui.tools.toolErrorMessage
import it.lorefice.fabscan.ui.tools.workDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

enum class EditMode { EDIT, SIGNATURE }

internal enum class EditTool(val label: String, val icon: ImageVector) {
    SELECT("Seleziona", Icons.Filled.NearMe),
    TEXT("Testo", Icons.Filled.TextFields),
    HIGHLIGHT("Evidenzia", Icons.Filled.BorderColor),
    PEN("Penna", Icons.Filled.Draw),
    RECT("Oscura", Icons.Filled.CropSquare),
    IMAGE("Immagine", Icons.Filled.Image),
    SIGNATURE("Firma", Icons.Filled.Gesture),
}

private val inkColors = listOf(
    AndroidColor.BLACK,
    AndroidColor.rgb(26, 86, 196),
    AndroidColor.rgb(198, 40, 40),
)
private val penWidths = listOf(2f to "Sottile", 5f to "Medio", 9f to "Spesso")
private const val HIGHLIGHT_COLOR = 0xFFFFD54F.toInt()
private const val HIGHLIGHT_WIDTH = 18f

private data class ViewState(
    val bmpW: Int,
    val bmpH: Int,
    val fit: Float,
    val userScale: Float,
    val pan: Offset,
    val viewW: Int,
    val viewH: Int,
) {
    fun effScale(): Float = fit * userScale
    fun center(): Offset = Offset((viewW - bmpW * effScale()) / 2f, (viewH - bmpH * effScale()) / 2f)
    fun offset(): Offset = center() + pan
}

private data class TextDialogState(
    val existingId: String?,
    val x: Float,
    val y: Float,
    val initialText: String,
    val initialSize: Float,
)

@Composable
fun EditToolScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
    onExit: () -> Unit,
    mode: EditMode,
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size
    val measurer: TextMeasurer = rememberTextMeasurer()
    val handleRadiusPx = with(density) { 12.dp.toPx() }

    var pageIndex by remember { mutableStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageInfo by remember { mutableStateOf<PageInfo?>(null) }
    var userScale by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }

    var pages by remember { mutableStateOf<Map<Int, List<Ann>>>(emptyMap()) }
    var undoStack by remember { mutableStateOf<List<Map<Int, List<Ann>>>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<Map<Int, List<Ann>>>>(emptyList()) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var tool by remember { mutableStateOf(EditTool.SELECT) }
    var inkColor by remember { mutableStateOf(AndroidColor.BLACK) }
    var textColor by remember { mutableStateOf(AndroidColor.BLACK) }
    var penWidth by remember { mutableStateOf(5f) }
    var working by remember { mutableStateOf(false) }
    var donePages by remember { mutableStateOf(0) }
    var showExit by remember { mutableStateOf(false) }
    var textDialog by remember { mutableStateOf<TextDialogState?>(null) }
    var showSignatures by remember { mutableStateOf(mode == EditMode.SIGNATURE) }
    var showPad by remember { mutableStateOf(false) }
    var signatureRefresh by remember { mutableStateOf(0) }
    var currentStroke by remember { mutableStateOf<List<PdfPoint>>(emptyList()) }
    var currentRect by remember { mutableStateOf<PdfRect?>(null) }
    var lastTapTime by remember { mutableStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }

    val dirty = pages.values.any { it.isNotEmpty() }
    BackHandler(enabled = dirty && !working) { showExit = true }

    LaunchedEffect(source, pageIndex) {
        val src = source ?: return@LaunchedEffect
        userScale = 1f
        pan = Offset.Zero
        selectedId = null
        val previous = pageBitmap
        val bmp = runCatching { PdfOps.renderPage(src, pageIndex, 2000) }.getOrNull()
        val info = runCatching { PdfOps.pageInfo(src, pageIndex) }.getOrNull()
        pageBitmap = bmp
        pageInfo = info
        if (bmp == null) viewModel.message("Impossibile mostrare la pagina")
        if (previous != null && previous != bmp) {
            // Ritardo per non riciclare un bitmap ancora disegnato dall'ultimo frame.
            delay(1000)
            runCatching { previous.recycle() }
        }
    }
    DisposableEffect(Unit) {
        onDispose { pageBitmap?.let { runCatching { it.recycle() } } }
    }

    val bmp = pageBitmap
    val info = pageInfo
    val fit = if (bmp != null && viewSize.width > 0 && viewSize.height > 0) {
        minOf(viewSize.width.toFloat() / bmp.width, viewSize.height.toFloat() / bmp.height)
    } else 1f
    val viewState = ViewState(
        bmpW = bmp?.width ?: 1, bmpH = bmp?.height ?: 1,
        fit = fit, userScale = userScale, pan = pan,
        viewW = viewSize.width, viewH = viewSize.height,
    )
    val effScale = viewState.effScale()
    val effOffset = viewState.offset()
    val mapping = if (bmp != null && info != null && viewSize.width > 0) {
        ViewToPdf(
            info.width, info.height, info.rotation,
            bmp.width, bmp.height, effScale, effOffset.x, effOffset.y,
        )
    } else null
    val pxPerPt = if (bmp != null && mapping != null) bmp.width / mapping.displayWidth * effScale else 1f

    val currentMapping by rememberUpdatedState(mapping)
    val currentViewState by rememberUpdatedState(viewState)
    val currentPages by rememberUpdatedState(pages)
    val currentSelectedId by rememberUpdatedState(selectedId)
    val currentInkColor by rememberUpdatedState(inkColor)
    val currentPenWidth by rememberUpdatedState(penWidth)

    fun commitPages(newPages: Map<Int, List<Ann>>) {
        undoStack = (undoStack + pages).takeLast(50)
        redoStack = emptyList()
        pages = newPages
    }

    fun pushUndoSnapshot() {
        undoStack = (undoStack + pages).takeLast(50)
        redoStack = emptyList()
    }

    fun replaceAnn(updated: Ann) {
        val list = pages[pageIndex].orEmpty().map { if (it.id == updated.id) updated else it }
        pages = pages + (pageIndex to list)
    }

    fun undo() {
        val prev = undoStack.lastOrNull() ?: return
        redoStack = redoStack + pages
        pages = prev
        undoStack = undoStack.dropLast(1)
        selectedId = null
    }

    fun redo() {
        val next = redoStack.lastOrNull() ?: return
        undoStack = undoStack + pages
        pages = next
        redoStack = redoStack.dropLast(1)
        selectedId = null
    }

    fun deleteSelected() {
        val id = selectedId ?: return
        commitPages(pages + (pageIndex to pages[pageIndex].orEmpty().filterNot { it.id == id }))
        selectedId = null
    }

    fun save() {
        val src = source ?: return
        working = true
        donePages = 0
        scope.launch {
            try {
                val out = withContext(Dispatchers.IO) {
                    PdfTools.applyEdits(workDir(ctx), src, pages) { donePages = it }
                }
                val all = pages.values.flatten()
                val suffix = if (all.isNotEmpty() && all.all { it is SignatureAnn }) "firmato" else "modificato"
                val name = "${doc.name} ($suffix)"
                viewModel.createPdfs(listOf(out to name)) { ids ->
                    val redacted = pages.values.count { anns -> anns.any { it is RectAnn } }
                    viewModel.message(
                        if (redacted > 0) {
                            "Documento «$name» creato: ${if (redacted == 1) "1 pagina oscurata" else "$redacted pagine oscurate"} (il testo coperto è stato rimosso)"
                        } else {
                            "Documento «$name» creato"
                        }
                    )
                    pages = emptyMap()
                    undoStack = emptyList()
                    redoStack = emptyList()
                    onDone(ids)
                }
            } catch (e: Exception) {
                viewModel.message(toolErrorMessage(e))
            } finally {
                working = false
            }
        }
    }

    fun placeBitmap(bitmap: Bitmap, signature: Boolean) {
        val m = mapping ?: run { bitmap.recycle(); return }
        val w = m.displayWidth * if (signature) 0.35f else 0.4f
        val h = w * bitmap.height / bitmap.width
        val x = (m.displayWidth - w) / 2f
        val y = (m.displayHeight - h) / 2f
        val ann: Ann = if (signature) SignatureAnn(bitmap, x, y, w, h) else ImageAnn(bitmap, x, y, w, h)
        commitPages(pages + (pageIndex to (pages[pageIndex].orEmpty() + ann)))
        selectedId = ann.id
        tool = EditTool.SELECT
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }
                if (bitmap == null) {
                    viewModel.message("Impossibile leggere l'immagine")
                    return@launch
                }
                val scaled = withContext(Dispatchers.IO) {
                    val maxSide = maxOf(bitmap.width, bitmap.height)
                    if (maxSide > 1600) {
                        val s = 1600f / maxSide
                        val small = Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * s).roundToInt().coerceAtLeast(1),
                            (bitmap.height * s).roundToInt().coerceAtLeast(1),
                            true,
                        )
                        if (small != bitmap) bitmap.recycle()
                        small
                    } else bitmap
                }
                placeBitmap(scaled, signature = false)
            }
        }
    }

    fun selectTool(t: EditTool) {
        tool = t
        when (t) {
            EditTool.IMAGE -> imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            EditTool.SIGNATURE -> showSignatures = true
            else -> {}
        }
    }

    val gestureModifier = Modifier.pointerInput(tool, pageIndex) {
        val slop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()
        fun px(m: ViewToPdf): Float {
            val vs = currentViewState
            return vs.bmpW / m.displayWidth * vs.effScale()
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val start = down.position
            var last = start
            var moved = false
            var multi = false
            var prevSpan = 0f
            var prevCentroid = start
            var dragOriginal: Ann? = null
            var dragMode = 0
            var dragStartPdf = PdfPoint(0f, 0f)
            var undoPushed = false
            val stroke = mutableListOf<PdfPoint>()
            var rectAnchor: PdfPoint? = null

            fun pushUndo() {
                if (!undoPushed) {
                    undoPushed = true
                    pushUndoSnapshot()
                }
            }

            val m = currentMapping
            if (m != null) {
                val anns = currentPages[pageIndex].orEmpty()
                when (tool) {
                    EditTool.SELECT -> {
                        val sel = anns.find { it.id == currentSelectedId }
                        val selBounds = sel?.let { annViewBounds(it, m, px(m), measurer, density) }
                        if (selBounds != null &&
                            (start - Offset(selBounds.right, selBounds.bottom)).getDistance() <= handleRadiusPx * 2
                        ) {
                            dragMode = 2
                            dragOriginal = sel
                        } else {
                            val hit = anns.lastOrNull { a ->
                                annViewBounds(a, m, px(m), measurer, density)?.contains(start) == true
                            }
                            if (hit != null) {
                                selectedId = hit.id
                                dragMode = 1
                                dragOriginal = hit
                                dragStartPdf = m.viewToPdf(start.x, start.y)
                            } else {
                                selectedId = null
                            }
                        }
                    }
                    EditTool.PEN, EditTool.HIGHLIGHT -> {
                        stroke.add(m.viewToPdf(start.x, start.y))
                        currentStroke = stroke.toList()
                    }
                    EditTool.RECT -> rectAnchor = m.viewToPdf(start.x, start.y)
                    else -> {}
                }
            }

            var event: PointerEvent
            do {
                event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                when {
                    pressed.size >= 2 -> {
                        if (!multi) {
                            multi = true
                            stroke.clear()
                            currentStroke = emptyList()
                            rectAnchor = null
                            currentRect = null
                            dragMode = 0
                        }
                        val centroid = Offset(
                            pressed.map { it.position.x }.average().toFloat(),
                            pressed.map { it.position.y }.average().toFloat(),
                        )
                        val span = (pressed[0].position - pressed[1].position).getDistance()
                        if (prevSpan > 0f) {
                            val zoom = span / prevSpan
                            val panDelta = centroid - prevCentroid
                            val vs = currentViewState
                            val oldEff = vs.effScale()
                            val newScale = (vs.userScale * zoom).coerceIn(1f, 8f)
                            val newEff = vs.fit * newScale
                            val b = (centroid - vs.offset()) / oldEff
                            val newCenter = Offset(
                                (vs.viewW - vs.bmpW * newEff) / 2f,
                                (vs.viewH - vs.bmpH * newEff) / 2f,
                            )
                            pan = centroid - b * newEff - newCenter + panDelta
                            userScale = newScale
                        }
                        prevCentroid = centroid
                        prevSpan = span
                        event.changes.forEach { it.consume() }
                    }
                    pressed.size == 1 && !multi -> {
                        val change = pressed[0]
                        val pos = change.position
                        if ((pos - start).getDistance() > slop) moved = true
                        val mm = currentMapping
                        if (moved && mm != null) {
                            when (tool) {
                                EditTool.SELECT -> {
                                    val orig = dragOriginal
                                    if (orig != null) {
                                        pushUndo()
                                        val p = mm.viewToPdf(pos.x, pos.y)
                                        val updated = if (dragMode == 2) {
                                            resizedAnn(orig, p)
                                        } else {
                                            movedAnn(orig, p.x - dragStartPdf.x, p.y - dragStartPdf.y)
                                        }
                                        replaceAnn(updated)
                                    } else {
                                        pan = pan + (pos - last)
                                    }
                                }
                                EditTool.PEN, EditTool.HIGHLIGHT -> {
                                    stroke.add(mm.viewToPdf(pos.x, pos.y))
                                    currentStroke = stroke.toList()
                                }
                                EditTool.RECT -> {
                                    val a = rectAnchor
                                    if (a != null) {
                                        val p = mm.viewToPdf(pos.x, pos.y)
                                        currentRect = PdfRect(
                                            minOf(a.x, p.x), minOf(a.y, p.y),
                                            abs(p.x - a.x), abs(p.y - a.y),
                                        )
                                    }
                                }
                                else -> pan = pan + (pos - last)
                            }
                        }
                        change.consume()
                        last = pos
                    }
                    else -> event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })

            val mm = currentMapping
            if (!multi && mm != null) {
                if (!moved) {
                    when (tool) {
                        EditTool.SELECT -> {
                            val now = System.currentTimeMillis()
                            val hit = currentPages[pageIndex].orEmpty().lastOrNull { a ->
                                annViewBounds(a, mm, px(mm), measurer, density)?.contains(start) == true
                            }
                            if (hit is TextAnn &&
                                now - lastTapTime < 350 &&
                                (start - lastTapPos).getDistance() < slop * 3
                            ) {
                                textDialog = TextDialogState(hit.id, hit.x, hit.y, hit.text, hit.size)
                            }
                            lastTapTime = now
                            lastTapPos = start
                        }
                        EditTool.TEXT -> {
                            val p = mm.viewToPdf(start.x, start.y)
                            textDialog = TextDialogState(null, p.x, p.y, "", 14f)
                        }
                        EditTool.PEN, EditTool.HIGHLIGHT -> {
                            val p = mm.viewToPdf(start.x, start.y)
                            val highlight = tool == EditTool.HIGHLIGHT
                            val dot = InkAnn(
                                listOf(p, PdfPoint(p.x + 0.1f, p.y)),
                                if (highlight) HIGHLIGHT_WIDTH else currentPenWidth,
                                if (highlight) HIGHLIGHT_COLOR else currentInkColor,
                                highlight,
                            )
                            commitPages(currentPages + (pageIndex to (currentPages[pageIndex].orEmpty() + dot)))
                        }
                        else -> {}
                    }
                } else {
                    when (tool) {
                        EditTool.PEN, EditTool.HIGHLIGHT -> {
                            if (stroke.size >= 2) {
                                val highlight = tool == EditTool.HIGHLIGHT
                                val ink = InkAnn(
                                    stroke.toList(),
                                    if (highlight) HIGHLIGHT_WIDTH else currentPenWidth,
                                    if (highlight) HIGHLIGHT_COLOR else currentInkColor,
                                    highlight,
                                )
                                commitPages(currentPages + (pageIndex to (currentPages[pageIndex].orEmpty() + ink)))
                            }
                        }
                        EditTool.RECT -> {
                            val r = currentRect
                            if (r != null && r.width > 2f && r.height > 2f) {
                                commitPages(
                                    currentPages + (pageIndex to (currentPages[pageIndex].orEmpty() + RectAnn(r.x, r.y, r.width, r.height)))
                                )
                            }
                        }
                        else -> {}
                    }
                }
            }
            currentStroke = emptyList()
            currentRect = null
        }
    }

    val pageAnns = pages[pageIndex].orEmpty()
    val selectedAnn = if (tool == EditTool.SELECT) pageAnns.find { it.id == selectedId } else null
    val selectedBounds = if (selectedAnn != null && mapping != null) {
        annViewBounds(selectedAnn, mapping, pxPerPt, measurer, density)
    } else null

    Surface(modifier, color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (dirty) showExit = true else onExit() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                }
                Text(
                    if (mode == EditMode.EDIT) "Modifica" else "Firma",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { undo() }, enabled = undoStack.isNotEmpty() && !working) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Annulla")
                }
                IconButton(onClick = { redo() }, enabled = redoStack.isNotEmpty() && !working) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Ripeti")
                }
                Button(
                    onClick = { save() },
                    enabled = dirty && !working && source != null,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text("Salva")
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val prevEnabled = pageIndex > 0 && !working
                val nextEnabled = pageIndex < pageCount - 1 && !working
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(enabled = prevEnabled) { pageIndex-- },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.ChevronLeft,
                        contentDescription = "Pagina precedente",
                        tint = if (prevEnabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    "${pageIndex + 1} / $pageCount",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(enabled = nextEnabled) { pageIndex++ },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = "Pagina successiva",
                        tint = if (nextEnabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (working) ToolProgress(donePages, pageCount)
            val selectionColor = MaterialTheme.colorScheme.primary
            Box(
                Modifier.fillMaxWidth().weight(1f).onSizeChanged { viewSize = it }
            ) {
                if (bmp == null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .shimmer()
                    )
                } else {
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clipToBounds()
                            .semantics { contentDescription = "Pagina ${pageIndex + 1}" }
                            .then(gestureModifier)
                    ) {
                        val bitmap = pageBitmap ?: return@Canvas
                        val m = mapping ?: return@Canvas
                        if (!bitmap.isRecycled) {
                            drawImage(
                                bitmap.asImageBitmap(),
                                dstOffset = IntOffset(effOffset.x.roundToInt(), effOffset.y.roundToInt()),
                                dstSize = IntSize(
                                    (bitmap.width * effScale).roundToInt().coerceAtLeast(1),
                                    (bitmap.height * effScale).roundToInt().coerceAtLeast(1),
                                ),
                            )
                        }
                        pageAnns.forEach { drawAnn(it, m, pxPerPt, measurer, density) }
                        if (currentStroke.size >= 2) {
                            val highlight = tool == EditTool.HIGHLIGHT
                            drawInk(
                                currentStroke,
                                if (highlight) HIGHLIGHT_WIDTH else penWidth,
                                if (highlight) HIGHLIGHT_COLOR else inkColor,
                                highlight, m, pxPerPt,
                            )
                        }
                        currentRect?.let { r ->
                            val tl = m.pdfToView(r.x, r.y + r.height)
                            drawRect(
                                Color.White,
                                topLeft = Offset(tl.x, tl.y),
                                size = Size(r.width * pxPerPt, r.height * pxPerPt),
                            )
                        }
                        if (selectedBounds != null) {
                            drawSelection(selectedBounds, selectionColor, handleRadiusPx)
                        }
                    }
                }
                if (selectedBounds != null) {
                    IconButton(
                        onClick = { deleteSelected() },
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (selectedBounds.right - 18.dp.toPx()).roundToInt(),
                                    (selectedBounds.top - 44.dp.toPx()).roundToInt(),
                                )
                            }
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Elimina",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (tool == EditTool.RECT) {
                Text(
                    "Il riquadro cancella davvero ciò che copre: nelle pagine oscurate il testo sotto sparisce dal file " +
                        "(la pagina diventa un'immagine e non si può più selezionare il testo).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("redact_hint"),
                )
            }
            if (tool == EditTool.PEN || tool == EditTool.TEXT || tool == EditTool.HIGHLIGHT) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (tool != EditTool.HIGHLIGHT) {
                        val active = if (tool == EditTool.TEXT) textColor else inkColor
                        inkColors.forEach { c ->
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(
                                        if (active == c) 2.dp else 1.dp,
                                        if (active == c) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    )
                                    .clickable {
                                        if (tool == EditTool.TEXT) textColor = c else inkColor = c
                                    }
                            )
                        }
                    }
                    if (tool == EditTool.PEN) {
                        Spacer(Modifier.width(6.dp))
                        penWidths.forEach { (w, label) ->
                            ToolChip(label, penWidth == w, !working) { penWidth = w }
                        }
                    }
                    if (tool == EditTool.HIGHLIGHT) {
                        Text(
                            "Evidenziatore giallo semitrasparente",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            BoxWithConstraints(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                // Tutti gli strumenti sempre visibili senza scorrere: una riga solo
                // se ogni etichetta ha spazio, altrimenti due righe (4 + 3).
                val rows = if (maxWidth >= 600.dp) {
                    listOf(EditTool.entries.toList())
                } else {
                    listOf(EditTool.entries.take(4), EditTool.entries.drop(4))
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rows.forEach { rowTools ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            rowTools.forEach { t ->
                                val selected = tool == t
                                val container = if (selected) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.surfaceVariant
                                val content = if (selected) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(container)
                                            .clickable(enabled = !working) { selectTool(t) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            t.icon,
                                            contentDescription = t.label,
                                            tint = content,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    Text(
                                        t.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = content,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    textDialog?.let { state ->
        TextAnnDialog(
            state = state,
            onDismiss = { textDialog = null },
            onConfirm = { text, size ->
                val list = pages[pageIndex].orEmpty()
                val newList = if (state.existingId != null) {
                    list.map {
                        if (it.id == state.existingId && it is TextAnn) it.copy(text = text, size = size) else it
                    }
                } else {
                    val ann = TextAnn(text, state.x, state.y, size, textColor)
                    selectedId = ann.id
                    list + ann
                }
                commitPages(pages + (pageIndex to newList))
                textDialog = null
            },
        )
    }

    if (showSignatures) {
        SignaturesSheet(
            refreshKey = signatureRefresh,
            onDismiss = { showSignatures = false },
            onPick = { file ->
                scope.launch {
                    val bitmap = withContext(Dispatchers.IO) {
                        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    }
                    if (bitmap == null) {
                        viewModel.message("Impossibile leggere la firma")
                    } else {
                        placeBitmap(bitmap, signature = true)
                        showSignatures = false
                    }
                }
            },
            onNew = { showPad = true },
        )
    }
    if (showPad) {
        SignaturePadDialog(
            onDismiss = { showPad = false },
            onSaved = {
                signatureRefresh++
                showPad = false
            },
        )
    }
    if (showExit) {
        AlertDialog(
            onDismissRequest = { showExit = false },
            title = { Text("Uscire senza salvare?") },
            text = { Text("Le modifiche non salvate andranno perse.") },
            confirmButton = {
                TextButton(onClick = { showExit = false; onExit() }) { Text("Esci") }
            },
            dismissButton = {
                TextButton(onClick = { showExit = false }) { Text("Resta") }
            },
        )
    }
}

@Composable
private fun TextAnnDialog(
    state: TextDialogState,
    onDismiss: () -> Unit,
    onConfirm: (String, Float) -> Unit,
) {
    var text by remember(state) { mutableStateOf(state.initialText) }
    var sizeText by remember(state) { mutableStateOf(state.initialSize.roundToInt().toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (state.existingId != null) "Modifica testo" else "Aggiungi testo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Testo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = sizeText,
                    onValueChange = { sizeText = it },
                    label = { Text("Dimensione (pt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim(), sizeText.toFloatOrNull()?.coerceIn(4f, 200f) ?: 14f) },
                enabled = text.isNotBlank(),
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annulla") }
        },
    )
}
