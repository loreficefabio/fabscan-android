package it.lorefice.fabscan.ui.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val mergeNameFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm")

@Composable
fun MergeScreen(
    viewModel: AppViewModel,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(listOf<String>()) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPdf(uri) { id -> chosen = chosen + id }
        }
    }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        // Due intestazioni fisse prima dell'elenco ordinabile.
        val offset = documents.size + 2
        chosen = chosen.toMutableList().apply {
            if (isEmpty()) return@apply
            val moved = removeAt((from.index - offset).coerceIn(0, size - 1))
            add((to.index - offset).coerceIn(0, size), moved)
        }
    }
    val chosenDocs = chosen.mapNotNull { id -> documents.find { it.id == id } }

    Column(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header-archive") {
                Text("Scegli dall'archivio", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(documents, key = { _, doc -> "pick-${doc.id}" }) { _, doc ->
                val order = chosen.indexOf(doc.id)
                Card(
                    onClick = {
                        chosen = if (order >= 0) chosen - doc.id else chosen + doc.id
                    },
                    enabled = !working,
                    modifier = Modifier.testTag("merge_card_${doc.id}"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = order >= 0,
                            onCheckedChange = {
                                chosen = if (order >= 0) chosen - doc.id else chosen + doc.id
                            },
                            enabled = !working,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                doc.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val count = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size
                            Text(
                                if (count == 1) "1 pagina" else "$count pagine",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (order >= 0) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    "${order + 1}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            }
            item(key = "header-chosen") {
                Text("Ordine di unione", style = MaterialTheme.typography.titleMedium)
            }
            if (chosenDocs.isEmpty()) {
                item(key = "chosen-empty") {
                    Text(
                        "Seleziona almeno due documenti.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(chosenDocs, key = { _, doc -> "chosen-${doc.id}" }) { index, doc ->
                ReorderableItem(reorderState, key = "chosen-${doc.id}") { _ ->
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    "${index + 1}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                doc.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { chosen = chosen - doc.id }, enabled = !working) {
                                Icon(Icons.Filled.Close, contentDescription = "Togli dall'unione")
                            }
                            Icon(
                                Icons.Filled.DragHandle,
                                contentDescription = "Trascina per riordinare",
                                modifier = Modifier.longPressDraggableHandle().padding(8.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item(key = "add-pdf") {
                FilledTonalButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    enabled = !working,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Aggiungi PDF dal telefono")
                }
            }
        }
        ToolBottomBar {
            if (working) ToolProgress(done, total)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val docs = chosenDocs
                    if (docs.size < 2) return@Button
                    total = docs.sumOf { if (it.kind == DocKind.PDF) it.pageCount else it.pages.size }
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val out = withContext(Dispatchers.IO) {
                                val inputs = docs.map {
                                    PdfOps.sourcePdf(ctx, viewModel.store, viewModel.renderer, it)
                                }
                                PdfTools.merge(workDir(ctx), inputs) { done = it }
                            }
                            val name = "Unione ${mergeNameFormat.format(LocalDateTime.now())}"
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
                enabled = !working && chosenDocs.size >= 2,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(if (chosenDocs.size >= 2) "Unisci (${chosenDocs.size})" else "Unisci")
            }
        }
    }
}
