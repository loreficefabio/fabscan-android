package it.lorefice.fabscan.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.core.ScanDocument

private val pdfPageCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean = size > 12
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfDocumentScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    onBack: () -> Unit,
    onShare: (ScanDocument) -> Unit,
    onSave: (ScanDocument) -> Unit,
    onTool: (String) -> Unit,
) {
    val building by viewModel.buildingPdf.collectAsStateWithLifecycle()
    val cascade = rememberCascadeState()
    var renameOpen by remember { mutableStateOf(false) }
    var toolsSheetOpen by remember { mutableStateOf(false) }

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
        // Il numero di pagine mostrato si basa sul file vero (non solo su doc.json) ed è limitato,
        // così un archivio alterato o un PDF anomalo non fa creare elenchi enormi.
        var realCount by remember(doc.id, doc.updatedAt) { mutableStateOf(0) }
        LaunchedEffect(doc.id, doc.updatedAt) {
            realCount = withContext(Dispatchers.IO) {
                runCatching { PdfOps.pageCount(viewModel.store.pdfFile(doc)) }.getOrDefault(0)
            }.coerceIn(0, MAX_PREVIEW_PAGES)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(count = realCount, key = { it }) { pageIndex ->
                val index = pageIndex
                CascadeItem(
                    cascade,
                    itemKey = "pdf-page-$pageIndex",
                    index = index,
                    modifier = Modifier.animateItem(),
                ) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Box {
                            val bitmap = rememberPdfPageBitmap(viewModel, doc, pageIndex)
                            Crossfade(targetState = bitmap, label = "pdfPagePreview") { bmp ->
                                if (bmp != null) {
                                    Image(
                                        bmp.asImageBitmap(),
                                        contentDescription = "Pagina ${pageIndex + 1}",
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
                                    "${pageIndex + 1}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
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
}

@Composable
private fun rememberPdfPageBitmap(viewModel: AppViewModel, doc: ScanDocument, index: Int): Bitmap? {
    // source.pdf non cambia mai per un dato id: la rinomina non deve invalidare le anteprime.
    val key = "${doc.id}:$index"
    var bitmap by remember(key) { mutableStateOf(pdfPageCache[key]) }
    LaunchedEffect(key) {
        if (bitmap == null) {
            val loaded = runCatching {
                PdfOps.renderPage(viewModel.store.pdfFile(doc), index, 600)
            }.getOrNull()
            if (loaded != null) {
                pdfPageCache[key] = loaded
                bitmap = loaded
            }
        }
    }
    return bitmap
}

private const val MAX_PREVIEW_PAGES = 5000
