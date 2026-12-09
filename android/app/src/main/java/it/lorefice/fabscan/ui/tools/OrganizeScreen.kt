package it.lorefice.fabscan.ui.tools

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.PageOp
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import it.lorefice.fabscan.ui.CascadeItem
import it.lorefice.fabscan.ui.ConfirmDialog
import it.lorefice.fabscan.ui.rememberCascadeState
import it.lorefice.fabscan.ui.shimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import java.io.File
import java.util.UUID

private data class OrgItem(val key: String, val sourceIndex: Int, val rotation: Int)

private val organizeCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean = size > 36
}

@Composable
fun OrganizeScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var items by remember(doc.id) {
        mutableStateOf((0 until pageCount).map { OrgItem(UUID.randomUUID().toString(), it, 0) })
    }
    var selected by remember(doc.id) { mutableStateOf(setOf<String>()) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }

    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        items = items.toMutableList().apply {
            val moved = removeAt(from.index)
            add(to.index.coerceAtMost(size), moved)
        }
    }
    val cascade = rememberCascadeState()
    val hasSelection = selected.isNotEmpty()

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        if (working) ToolProgress(done, items.size)
        if (items.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    "Nessuna pagina rimasta.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                    ReorderableItem(reorderState, key = item.key) { dragging ->
                        val elevation by animateDpAsState(if (dragging) 10.dp else 1.dp, label = "elevation")
                        val scale by animateFloatAsState(if (dragging) 1.05f else 1f, label = "scale")
                        val isSelected = item.key in selected
                        CascadeItem(
                            cascade,
                            itemKey = item.key,
                            index = index,
                            modifier = Modifier.animateItem(),
                        ) {
                            Card(
                                onClick = {
                                    selected = if (isSelected) selected - item.key else selected + item.key
                                },
                                enabled = !working,
                                modifier = Modifier
                                    .longPressDraggableHandle()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    },
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = elevation),
                            ) {
                                Box {
                                    val bitmap = rememberOrganizeBitmap(source, doc.id, item.sourceIndex, item.rotation)
                                    Crossfade(targetState = bitmap, label = "organizePreview") { bmp ->
                                        if (bmp != null) {
                                            Image(
                                                bmp.asImageBitmap(),
                                                contentDescription = "Pagina ${index + 1}",
                                                modifier = Modifier.fillMaxWidth(),
                                                contentScale = ContentScale.FillWidth,
                                            )
                                        } else {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(0.75f)
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .shimmer()
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                                        shape = CircleShape,
                                        color = Color(0xFF2B1D17).copy(alpha = 0.85f),
                                    ) {
                                        Text(
                                            "${index + 1}",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Selezionata",
                                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        ToolBottomBar {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ActionButton(Icons.AutoMirrored.Filled.RotateLeft, "Sinistra", !working && hasSelection) {
                    items = items.map {
                        if (it.key in selected) it.copy(rotation = (it.rotation + 270) % 360) else it
                    }
                }
                ActionButton(Icons.AutoMirrored.Filled.RotateRight, "Destra", !working && hasSelection) {
                    items = items.map {
                        if (it.key in selected) it.copy(rotation = (it.rotation + 90) % 360) else it
                    }
                }
                ActionButton(Icons.Filled.ContentCopy, "Duplica", !working && hasSelection) {
                    items = items.flatMap {
                        if (it.key in selected) listOf(it, it.copy(key = UUID.randomUUID().toString()))
                        else listOf(it)
                    }
                }
                ActionButton(Icons.Filled.Delete, "Elimina", !working && hasSelection) {
                    confirmDelete = true
                }
                ActionButton(Icons.Filled.SelectAll, "Tutte", !working && items.isNotEmpty()) {
                    selected = if (selected.size == items.size) emptySet() else items.map { it.key }.toSet()
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val ops = items.map { PageOp(it.sourceIndex, it.rotation) }
                            val out = withContext(Dispatchers.IO) {
                                PdfTools.organize(workDir(ctx), src, ops) { done = it }
                            }
                            val name = "${doc.name} (organizzato)"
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
                enabled = !working && items.isNotEmpty() && source != null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Salva come nuovo documento")
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            text = "Eliminare ${selected.size} pagine dalla copia? L'originale non cambia.",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                items = items.filterNot { it.key in selected }
                selected = emptySet()
                confirmDelete = false
            },
        )
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun rememberOrganizeBitmap(source: File?, docId: String, index: Int, rotation: Int): Bitmap? {
    val key = "$docId:$index:$rotation"
    var bitmap by remember(key) { mutableStateOf(organizeCache[key]) }
    LaunchedEffect(key, source) {
        if (bitmap == null && source != null) {
            val loaded = runCatching {
                val base = PdfOps.renderPage(source, index, 400)
                if (rotation == 0) {
                    base
                } else {
                    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                    val rotated = Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true)
                    if (rotated != base) base.recycle()
                    rotated
                }
            }.getOrNull()
            if (loaded != null) {
                organizeCache[key] = loaded
                bitmap = loaded
            }
        }
    }
    return bitmap
}
