package it.lorefice.fabscan.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.lorefice.fabscan.android.Renderer
import it.lorefice.fabscan.core.Adjust
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.Filter
import it.lorefice.fabscan.core.Page
import it.lorefice.fabscan.core.ScanDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

private val pageCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean = size > 12
}

private val filterLabels = listOf(
    Filter.ORIGINAL to "Originale",
    Filter.GREY to "Grigi",
    Filter.BW to "Bianco e nero",
    Filter.COLOR to "Colori",
)

@Composable
private fun rememberPageBitmap(renderer: Renderer, doc: ScanDocument, page: Page): Bitmap? {
    val effectiveFilter = page.filter ?: doc.filter
    val key = "${page.id}:${page.rotation}:$effectiveFilter:${doc.adjust}"
    var bitmap by remember(key) { mutableStateOf(pageCache[key]) }
    LaunchedEffect(key) {
        if (bitmap == null) {
            val loaded = runCatching { renderer.pageBitmap(doc, page, 600) }.getOrNull()
            if (loaded != null) {
                pageCache[key] = loaded
                bitmap = loaded
            }
        }
    }
    return bitmap
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScreen(
    viewModel: AppViewModel,
    documentId: String,
    onBack: () -> Unit,
    onAddPages: () -> Unit,
    onShare: (ScanDocument) -> Unit,
    onSave: (ScanDocument) -> Unit,
    onTool: (String) -> Unit,
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val building by viewModel.buildingPdf.collectAsStateWithLifecycle()
    val doc = documents.find { it.id == documentId }

    if (doc == null) {
        LaunchedEffect(documentId) {
            val exists = withContext(Dispatchers.IO) { viewModel.store.get(documentId) != null }
            if (!exists) onBack()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (doc.kind == DocKind.PDF) {
        PdfDocumentScreen(
            viewModel = viewModel,
            doc = doc,
            onBack = onBack,
            onShare = onShare,
            onSave = onSave,
            onTool = onTool,
        )
        return
    }

    var pages by remember(doc.id) { mutableStateOf(doc.pages) }
    LaunchedEffect(doc.pages) { pages = doc.pages }

    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        pages = pages.toMutableList().apply {
            val moved = removeAt(from.index)
            add(to.index.coerceAtMost(size), moved)
        }
    }
    LaunchedEffect(reorderState.isAnyItemDragging) {
        if (!reorderState.isAnyItemDragging && pages != doc.pages) {
            viewModel.update(doc.copy(pages = pages))
        }
    }

    val cascade = rememberCascadeState()
    var renameOpen by remember { mutableStateOf(false) }
    var toolsSheetOpen by remember { mutableStateOf(false) }
    var pageToDelete by remember { mutableStateOf<Page?>(null) }
    var adjustOpen by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            doc.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { renameOpen = true },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { adjustOpen = !adjustOpen },
                            enabled = !building,
                            modifier = Modifier.testTag("adjust_chip"),
                        ) {
                            Icon(
                                Icons.Filled.Tune,
                                contentDescription = "Regola luminosità e contrasto",
                                tint = if (adjustOpen || !doc.adjust.isNeutral) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                if (building) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val buttonModifier = Modifier.weight(1f).height(52.dp)
                    val buttonPadding = PaddingValues(horizontal = 8.dp)
                    FilledTonalButton(
                        onClick = { onSave(doc) },
                        enabled = !building,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = buttonPadding,
                        modifier = buttonModifier.testTag("doc_action_save"),
                    ) {
                        Text("Salva", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { toolsSheetOpen = true },
                        enabled = !building,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = buttonPadding,
                        modifier = buttonModifier.testTag("doc_action_tools"),
                    ) {
                        Text("Strumenti", maxLines = 1)
                    }
                    Button(
                        onClick = { onShare(doc) },
                        enabled = !building,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = buttonPadding,
                        modifier = buttonModifier.testTag("doc_action_share"),
                    ) {
                        Text("Condividi", maxLines = 1)
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filterLabels.forEach { (filter, label) ->
                    FilterChip(
                        selected = doc.filter == filter,
                        onClick = { viewModel.update(doc.copy(filter = filter)) },
                        modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                        label = { Text(label) },
                        enabled = !building,
                        shape = CircleShape,
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.inverseSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.inverseOnSurface,
                        ),
                    )
                }
            }
            if (adjustOpen) {
                AdjustPanel(
                    filter = doc.filter,
                    adjust = doc.adjust,
                    enabled = !building,
                    onChange = { viewModel.update(doc.copy(adjust = it)) },
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(170.dp),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                    ReorderableItem(reorderState, key = page.id) { dragging ->
                        val elevation by animateDpAsState(if (dragging) 10.dp else 1.dp, label = "elevation")
                        val scale by animateFloatAsState(if (dragging) 1.05f else 1f, label = "scale")
                        var menuOpen by remember { mutableStateOf(false) }
                        val handleModifier = Modifier.longPressDraggableHandle()
                        CascadeItem(
                            cascade,
                            itemKey = page.id,
                            index = index,
                            modifier = Modifier.animateItem(),
                        ) {
                            Card(
                                modifier = handleModifier
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    },
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = elevation),
                            ) {
                                Box {
                                    val bitmap = rememberPageBitmap(viewModel.renderer, doc, page)
                                    var displayed by remember(page.id) { mutableStateOf<Bitmap?>(null) }
                                    LaunchedEffect(bitmap) { if (bitmap != null) displayed = bitmap }
                                    Crossfade(targetState = displayed, label = "pagePreview") { bmp ->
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
                                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                                .clickable { menuOpen = true },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Filled.MoreVert,
                                                contentDescription = "Opzioni pagina",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuOpen,
                                            onDismissRequest = { menuOpen = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Ruota (+90°)") },
                                                leadingIcon = {
                                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null)
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    viewModel.update(
                                                        doc.copy(pages = doc.pages.map {
                                                            if (it.id == page.id) it.copy(rotation = (it.rotation + 90) % 360) else it
                                                        })
                                                    )
                                                },
                                            )
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("Filtro: come documento") },
                                                onClick = {
                                                    menuOpen = false
                                                    viewModel.update(
                                                        doc.copy(pages = doc.pages.map {
                                                            if (it.id == page.id) it.copy(filter = null) else it
                                                        })
                                                    )
                                                },
                                            )
                                            filterLabels.forEach { (filter, label) ->
                                                DropdownMenuItem(
                                                    text = { Text("Filtro: $label") },
                                                    onClick = {
                                                        menuOpen = false
                                                        viewModel.update(
                                                            doc.copy(pages = doc.pages.map {
                                                                if (it.id == page.id) it.copy(filter = filter) else it
                                                            })
                                                        )
                                                    },
                                                )
                                            }
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("Elimina pagina", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error,
                                                    )
                                                },
                                                onClick = { menuOpen = false; pageToDelete = page },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "add-pages") {
                    CascadeItem(
                        cascade,
                        itemKey = "add-pages",
                        index = pages.size,
                        modifier = Modifier.animateItem(),
                    ) {
                        AddPagesTile(onClick = onAddPages, enabled = !building)
                    }
                }
            }
        }
    }

    if (renameOpen) {
        NameDialog(
            title = "Rinomina documento",
            initial = doc.name,
            onDismiss = { renameOpen = false },
            onConfirm = { name ->
                viewModel.rename(doc.id, name)
                renameOpen = false
            },
        )
    }

    if (toolsSheetOpen) {
        DocumentToolsSheet(
            onDismiss = { toolsSheetOpen = false },
            onTool = { toolId ->
                toolsSheetOpen = false
                onTool(toolId)
            },
        )
    }

    pageToDelete?.let { page ->
        val isLast = doc.pages.size == 1
        ConfirmDialog(
            text = if (isLast) {
                "Eliminare l'ultima pagina? Il documento «${doc.name}» andrà nel cestino."
            } else {
                "Eliminare la pagina ${doc.pages.indexOf(page) + 1}?"
            },
            onDismiss = { pageToDelete = null },
            onConfirm = {
                pageToDelete = null
                if (isLast) {
                    viewModel.delete(doc.id)
                    onBack()
                } else {
                    viewModel.removePage(doc.id, page.id)
                }
            },
        )
    }
}

@Composable
private fun AddPagesTile(onClick: () -> Unit, enabled: Boolean) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
            .clip(MaterialTheme.shapes.medium)
            .testTag("add_pages_tile")
            .clickable(enabled = enabled, onClick = onClick)
            .drawBehind {
                drawRoundRect(
                    color = color,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f),
                    ),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = color)
            Spacer(Modifier.height(4.dp))
            Text("Aggiungi pagine", style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

/** Cursori per regolare l'immagine: luminosità e contrasto, oppure "Più scuro" per il bianco e nero. */
@Composable
private fun AdjustPanel(filter: Filter, adjust: Adjust, enabled: Boolean, onChange: (Adjust) -> Unit) {
    var brightness by remember(adjust) { mutableStateOf(adjust.brightness.toFloat()) }
    var contrast by remember(adjust) { mutableStateOf(adjust.contrast.toFloat()) }
    var darkness by remember(adjust) { mutableStateOf(adjust.darkness.toFloat()) }
    fun commit() = onChange(Adjust(brightness.toInt(), contrast.toInt(), darkness.toInt()))
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (filter == Filter.BW) {
                SliderRow("Più scuro", darkness, enabled, "adjust_darkness", { darkness = it }, ::commit)
            } else {
                SliderRow("Luminosità", brightness, enabled, "adjust_brightness", { brightness = it }, ::commit)
                SliderRow("Contrasto", contrast, enabled, "adjust_contrast", { contrast = it }, ::commit)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = {
                        brightness = 0f; contrast = 0f; darkness = 0f
                        commit()
                    },
                    enabled = enabled && !adjust.isNeutral,
                ) { Text("Azzera") }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    enabled: Boolean,
    tag: String,
    onValue: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(0.32f), style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = value,
            onValueChange = onValue,
            onValueChangeFinished = onFinished,
            valueRange = -100f..100f,
            enabled = enabled,
            modifier = Modifier.weight(0.68f).testTag(tag),
        )
    }
}
