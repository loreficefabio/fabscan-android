package it.lorefice.fabscan.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.CropRect
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import it.lorefice.fabscan.ui.shimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.min

private val cropCache = object : LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean = size > 4
}

@Composable
fun CropScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var page by remember(doc.id) { mutableStateOf(0) }
    var applyAll by remember { mutableStateOf(false) }
    var sharedRect by remember { mutableStateOf(CropRect.FULL) }
    val perPage = remember(doc.id) { mutableStateMapOf<Int, CropRect>() }
    var working by remember { mutableStateOf(false) }

    val readRect = { if (applyAll) sharedRect else perPage[page] ?: CropRect.FULL }
    val writeRect: (CropRect) -> Unit = { r -> if (applyAll) sharedRect = r else perPage[page] = r }

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(16.dp)) {
            val bitmap = rememberCropBitmap(source, doc.id, page)
            if (bitmap == null) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).shimmer()
                )
            } else {
                val boxW = constraints.maxWidth.toFloat()
                val boxH = constraints.maxHeight.toFloat()
                val scale = min(boxW / bitmap.width, boxH / bitmap.height)
                val dispW = bitmap.width * scale
                val dispH = bitmap.height * scale
                val offX = (boxW - dispW) / 2f
                val offY = (boxH - dispH) / 2f
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = "Pagina ${page + 1}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
                val primary = MaterialTheme.colorScheme.primary
                Canvas(
                    Modifier.fillMaxSize().pointerInput(page, dispW, dispH) {
                        val touch = 28.dp.toPx()
                        val minSpan = CropRect.MIN_FRACTION
                        var mode = -1
                        var start = CropRect.FULL
                        var totalX = 0f
                        var totalY = 0f
                        detectDragGestures(
                            onDragStart = { pos ->
                                val r = readRect()
                                val l = offX + r.left * dispW
                                val t = offY + r.top * dispH
                                val rr = offX + r.right * dispW
                                val b = offY + r.bottom * dispH
                                fun near(x: Float, y: Float) =
                                    abs(pos.x - x) < touch && abs(pos.y - y) < touch
                                mode = when {
                                    near(l, t) -> 0
                                    near(rr, t) -> 1
                                    near(rr, b) -> 2
                                    near(l, b) -> 3
                                    pos.x in l..rr && pos.y in t..b -> 4
                                    else -> -1
                                }
                                start = r
                                totalX = 0f
                                totalY = 0f
                            },
                            onDrag = { change, drag ->
                                if (mode < 0) return@detectDragGestures
                                change.consume()
                                totalX += drag.x
                                totalY += drag.y
                                val fx = totalX / dispW
                                val fy = totalY / dispH
                                var left = start.left
                                var top = start.top
                                var right = start.right
                                var bottom = start.bottom
                                when (mode) {
                                    0 -> {
                                        left = (start.left + fx).coerceIn(0f, start.right - minSpan)
                                        top = (start.top + fy).coerceIn(0f, start.bottom - minSpan)
                                    }
                                    1 -> {
                                        right = (start.right + fx).coerceIn(start.left + minSpan, 1f)
                                        top = (start.top + fy).coerceIn(0f, start.bottom - minSpan)
                                    }
                                    2 -> {
                                        right = (start.right + fx).coerceIn(start.left + minSpan, 1f)
                                        bottom = (start.bottom + fy).coerceIn(start.top + minSpan, 1f)
                                    }
                                    3 -> {
                                        left = (start.left + fx).coerceIn(0f, start.right - minSpan)
                                        bottom = (start.bottom + fy).coerceIn(start.top + minSpan, 1f)
                                    }
                                    4 -> {
                                        val w = start.right - start.left
                                        val h = start.bottom - start.top
                                        left = (start.left + fx).coerceIn(0f, 1f - w)
                                        top = (start.top + fy).coerceIn(0f, 1f - h)
                                        right = (left + w).coerceAtMost(1f)
                                        bottom = (top + h).coerceAtMost(1f)
                                    }
                                }
                                writeRect(CropRect(left, top, right, bottom))
                            },
                        )
                    }
                ) {
                    val r = readRect()
                    val l = offX + r.left * dispW
                    val t = offY + r.top * dispH
                    val rr = offX + r.right * dispW
                    val b = offY + r.bottom * dispH
                    val dim = Color.Black.copy(alpha = 0.45f)
                    drawRect(dim, topLeft = Offset(0f, 0f), size = Size(size.width, t))
                    drawRect(dim, topLeft = Offset(0f, b), size = Size(size.width, size.height - b))
                    drawRect(dim, topLeft = Offset(0f, t), size = Size(l, b - t))
                    drawRect(dim, topLeft = Offset(rr, t), size = Size(size.width - rr, b - t))
                    drawRect(
                        primary,
                        topLeft = Offset(l, t),
                        size = Size(rr - l, b - t),
                        style = Stroke(2.dp.toPx()),
                    )
                    listOf(Offset(l, t), Offset(rr, t), Offset(rr, b), Offset(l, b)).forEach { corner ->
                        drawCircle(Color.White, 10.dp.toPx(), corner)
                        drawCircle(primary, 7.dp.toPx(), corner)
                    }
                }
            }
        }
        ToolBottomBar {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { page-- }, enabled = !working && page > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Pagina precedente")
                }
                Text(
                    "Pagina ${page + 1} di $pageCount",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = { page++ }, enabled = !working && page < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Pagina successiva")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Applica a tutte le pagine",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = applyAll, onCheckedChange = { applyAll = it }, enabled = !working)
            }
            if (working) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer,
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    val rects = if (applyAll) {
                        (0 until pageCount).associateWith { sharedRect }
                    } else {
                        perPage.toMap()
                    }
                    working = true
                    scope.launch {
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfTools.crop(workDir(ctx), src, rects)
                            }
                            val name = "${doc.name} (ritagliato)"
                            viewModel.createPdfs(listOf(out to name)) { ids ->
                                viewModel.message("Documento «$name» creato")
                                onDone(ids)
                            }
                        } catch (e: Exception) {
                            viewModel.message(toolErrorMessage(e))
                        } finally {
                            working = false
                        }
                    }
                },
                enabled = !working && source != null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Ritaglia")
            }
        }
    }
}

@Composable
private fun rememberCropBitmap(source: File?, docId: String, page: Int): Bitmap? {
    val key = "$docId:$page"
    var bitmap by remember(key) { mutableStateOf(cropCache[key]) }
    LaunchedEffect(key, source) {
        if (bitmap == null && source != null) {
            val loaded = runCatching { PdfOps.renderPage(source, page, 1200) }.getOrNull()
            if (loaded != null) {
                cropCache[key] = loaded
                bitmap = loaded
            }
        }
    }
    return bitmap
}
