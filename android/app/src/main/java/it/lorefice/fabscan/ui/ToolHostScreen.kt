package it.lorefice.fabscan.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.tools.CompressScreen
import it.lorefice.fabscan.ui.tools.CropScreen
import it.lorefice.fabscan.ui.tools.MergeScreen
import it.lorefice.fabscan.ui.tools.OcrScreen
import it.lorefice.fabscan.ui.tools.OrganizeScreen
import it.lorefice.fabscan.ui.tools.PdfMarkdownScreen
import it.lorefice.fabscan.ui.tools.PdfToJpgScreen
import it.lorefice.fabscan.ui.tools.ProtectScreen
import it.lorefice.fabscan.ui.tools.RotateScreen
import it.lorefice.fabscan.ui.tools.SplitScreen
import it.lorefice.fabscan.ui.tools.edit.EditMode
import it.lorefice.fabscan.ui.tools.edit.EditToolScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val pickerDateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ITALY)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolHostScreen(
    viewModel: AppViewModel,
    toolId: String,
    docId: String?,
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit,
    onOpenArchive: () -> Unit,
) {
    val tool = toolById(toolId)
    if (tool == null) {
        LaunchedEffect(toolId) { onBack() }
        return
    }

    val documents by viewModel.documents.collectAsStateWithLifecycle()
    var chosenDocId by remember(toolId) { mutableStateOf(docId) }
    val choosing = tool.needsDocument && chosenDocId == null
    val chosenDoc = chosenDocId?.let { id -> documents.find { it.id == id } }
    // L'editor modifica/firma disegna la propria barra (titolo + freccia con conferma
    // di uscita + controlli pagina): la barra dell'host sarebbe duplicata.
    val editorActive = (tool.id == "modifica" || tool.id == "firma") && !choosing && chosenDoc != null

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            if (!editorActive) {
                TopAppBar(
                    title = {
                        Text(
                            if (choosing) "Scegli documento" else tool.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
            }
        },
    ) { padding ->
        if (choosing) {
            if (documents.isEmpty()) {
                Box(
                    Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Nessun documento nell'archivio.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val cascade = rememberCascadeState()
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(documents, key = { _, doc -> doc.id }) { index, doc ->
                        CascadeItem(
                            cascade,
                            itemKey = doc.id,
                            index = index,
                            modifier = Modifier.animateItem(),
                        ) {
                            PickerCard(
                                doc = doc,
                                store = viewModel.store,
                                onClick = { chosenDocId = doc.id },
                            )
                        }
                    }
                }
            }
        } else if (tool.needsDocument && chosenDoc == null) {
            if (documents.isNotEmpty()) {
                LaunchedEffect(chosenDocId) { onBack() }
            }
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val onDone: (List<String>) -> Unit = { ids ->
                if (ids.size == 1) onOpenDocument(ids[0]) else onOpenArchive()
            }
            val contentModifier = Modifier.fillMaxSize().padding(padding)
            when (tool.id) {
                "organize" -> OrganizeScreen(viewModel, chosenDoc!!, contentModifier, onDone)
                "rotate" -> RotateScreen(viewModel, chosenDoc!!, contentModifier, onDone)
                "split" -> SplitScreen(viewModel, chosenDoc!!, contentModifier, onDone)
                "merge" -> MergeScreen(viewModel, contentModifier, onDone)
                "compress" -> CompressScreen(viewModel, chosenDoc!!, contentModifier, onDone)
                "crop" -> CropScreen(viewModel, chosenDoc!!, contentModifier, onDone)
                "pdf_jpg" -> PdfToJpgScreen(viewModel, chosenDoc!!, contentModifier)
                "ocr" -> OcrScreen(viewModel, chosenDoc!!, contentModifier, onDone)
                "pdf_markdown" -> PdfMarkdownScreen(viewModel, chosenDoc!!, contentModifier)
                "protect" -> ProtectScreen(viewModel, chosenDoc!!, contentModifier)
                "modifica" -> EditToolScreen(viewModel, chosenDoc!!, contentModifier, onDone, onBack, EditMode.EDIT)
                "firma" -> EditToolScreen(viewModel, chosenDoc!!, contentModifier, onDone, onBack, EditMode.SIGNATURE)
                else -> {
                    Column(
                        modifier = contentModifier.padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            tool.icon,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(tool.title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (tool.available) tool.description else "In arrivo in una prossima versione.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (chosenDoc != null) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Documento: ${chosenDoc.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerCard(doc: ScanDocument, store: ArchiveStore, onClick: () -> Unit) {
    var thumb by remember(doc.id, doc.updatedAt) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(doc.id, doc.updatedAt) {
        thumb = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(store.thumbFile(doc).absolutePath) }.getOrNull()
        }
    }
    Card(
        onClick = onClick,
        modifier = Modifier.testTag("picker_card_${doc.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bitmap = thumb
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 52.dp, height = 68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    Modifier
                        .size(width = 52.dp, height = 68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        .shimmer()
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    doc.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    pickerDateFormat.format(
                        Instant.ofEpochMilli(doc.updatedAt).atZone(ZoneId.systemDefault())
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val count = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size
                Text(
                    if (count == 1) "1 pagina" else "$count pagine",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
