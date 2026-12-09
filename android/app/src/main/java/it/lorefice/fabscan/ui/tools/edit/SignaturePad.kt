package it.lorefice.fabscan.ui.tools.edit

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.lorefice.fabscan.ui.shimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

internal fun signaturesDir(ctx: Context): File = File(ctx.filesDir, "signatures").apply { mkdirs() }

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SignaturesSheet(
    refreshKey: Int,
    onDismiss: () -> Unit,
    onPick: (File) -> Unit,
    onNew: () -> Unit,
) {
    val ctx = LocalContext.current
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var toDelete by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(refreshKey) {
        files = withContext(Dispatchers.IO) {
            signaturesDir(ctx).listFiles()
                ?.filter { it.extension == "png" }
                ?.sortedByDescending { it.name }
                .orEmpty()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text("Le tue firme", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onNew,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Filled.Draw, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Nuova firma")
            }
            Spacer(Modifier.height(12.dp))
            if (files.isEmpty()) {
                Text(
                    "Nessuna firma salvata. Creane una con «Nuova firma».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            files.forEach { file ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().combinedClickable(
                        onLongClick = { toDelete = file },
                        onClick = { onPick(file) },
                    ),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(72.dp).padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SignatureThumb(file)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Text(
                "Tocca una firma per inserirla nella pagina. Pressione lunga per eliminarla.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    toDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminare questa firma?") },
            confirmButton = {
                TextButton(onClick = {
                    file.delete()
                    files = files.filterNot { it == file }
                    toDelete = null
                }) { Text("Elimina") }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Annulla") }
            },
        )
    }
}

@Composable
private fun SignatureThumb(file: File) {
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }
    val b = bitmap
    if (b != null && !b.isRecycled) {
        Image(
            b.asImageBitmap(),
            contentDescription = "Firma salvata",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    } else {
        Box(Modifier.fillMaxSize().shimmer())
    }
}

@Composable
internal fun SignaturePadDialog(onDismiss: () -> Unit, onSaved: (File) -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    DisposableEffect(Unit) {
        val previous = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose { activity?.requestedOrientation = previous }
    }

    var path by remember { mutableStateOf(Path()) }
    var inkBounds by remember { mutableStateOf<Rect?>(null) }
    var inkColor by remember { mutableStateOf(Color.Black) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var strokeVersion by remember { mutableStateOf(0) }
    val hasInk = inkBounds != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Nuova firma", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    listOf(Color.Black, Color(0xFF1A56C4)).forEach { c ->
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    if (inkColor == c) 2.dp else 1.dp,
                                    MaterialTheme.colorScheme.primary,
                                    CircleShape,
                                )
                                .clickable { inkColor = c }
                        )
                    }
                    TextButton(onClick = {
                        path = Path()
                        inkBounds = null
                        strokeVersion++
                    }) {
                        Text("Cancella")
                    }
                    Button(
                        enabled = hasInk,
                        onClick = {
                            val bounds = inkBounds ?: return@Button
                            val saved = saveSignature(ctx, path, inkColor, bounds, canvasSize)
                            if (saved != null) onSaved(saved)
                        },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Salva firma")
                    }
                }
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                var last = down.position
                                path.moveTo(last.x, last.y)
                                inkBounds = expandBounds(inkBounds, last)
                                strokeVersion++
                                var event: PointerEvent
                                do {
                                    event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.pressed }
                                    if (change != null) {
                                        val pos = change.position
                                        val mid = Offset((last.x + pos.x) / 2f, (last.y + pos.y) / 2f)
                                        path.quadraticBezierTo(last.x, last.y, mid.x, mid.y)
                                        inkBounds = expandBounds(inkBounds, pos)
                                        last = pos
                                        strokeVersion++
                                        change.consume()
                                    }
                                } while (event.changes.any { it.pressed })
                                path.lineTo(last.x, last.y)
                                strokeVersion++
                            }
                        }
                ) {
                    // strokeVersion invalida il disegno a ogni tratto (Path è mutabile).
                    @Suppress("UNUSED_EXPRESSION")
                    strokeVersion
                    drawPath(path, inkColor, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

private fun expandBounds(bounds: Rect?, p: Offset): Rect =
    if (bounds == null) Rect(p.x, p.y, p.x, p.y)
    else Rect(
        minOf(bounds.left, p.x), minOf(bounds.top, p.y),
        maxOf(bounds.right, p.x), maxOf(bounds.bottom, p.y),
    )

private fun saveSignature(
    ctx: Context,
    path: Path,
    color: Color,
    bounds: Rect,
    canvasSize: IntSize,
): File? {
    if (canvasSize.width <= 0 || canvasSize.height <= 0) return null
    val pad = 12f
    val left = (bounds.left - pad).coerceIn(0f, canvasSize.width.toFloat()).roundToInt()
    val top = (bounds.top - pad).coerceIn(0f, canvasSize.height.toFloat()).roundToInt()
    val right = (bounds.right + pad).coerceIn(0f, canvasSize.width.toFloat()).roundToInt()
    val bottom = (bounds.bottom + pad).coerceIn(0f, canvasSize.height.toFloat()).roundToInt()
    val width = right - left
    val height = bottom - top
    if (width < 2 || height < 2) return null
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    return try {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color.toArgb()
        }
        val canvas = android.graphics.Canvas(bitmap)
        canvas.translate(-left.toFloat(), -top.toFloat())
        canvas.drawPath(path.asAndroidPath(), paint)
        val file = File(signaturesDir(ctx), "sig-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file
    } catch (e: Exception) {
        null
    } finally {
        bitmap.recycle()
    }
}
