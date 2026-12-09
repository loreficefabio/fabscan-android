package it.lorefice.fabscan.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.PageOp
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.PageRanges
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RotateScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var allPages by remember { mutableStateOf(true) }
    var rangesText by remember { mutableStateOf("") }
    var angle by remember { mutableStateOf(90) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Quali pagine?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolChip("Tutte le pagine", allPages, !working) { allPages = true }
                ToolChip("Pagine:", !allPages, !working) { allPages = false }
            }
            if (!allPages) {
                OutlinedTextField(
                    value = rangesText,
                    onValueChange = { rangesText = it; error = null },
                    label = { Text("Intervalli (es. 1-3, 5, 9-)") },
                    supportingText = error?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    isError = error != null,
                    enabled = !working,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("Angolo", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(90, 180, 270).forEach { value ->
                    ToolChip("$value°", angle == value, !working) { angle = value }
                }
            }
        }
        ToolBottomBar {
            if (working) ToolProgress(done, pageCount)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    val targets = if (allPages) {
                        (0 until pageCount).toSet()
                    } else {
                        val ranges = try {
                            PageRanges.parse(rangesText, pageCount)
                        } catch (e: IllegalArgumentException) {
                            error = e.message
                            return@Button
                        }
                        ranges.flatMap { it.toList() }.toSet()
                    }
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val ops = (0 until pageCount).map {
                                PageOp(it, if (it in targets) angle else 0)
                            }
                            val out = withContext(Dispatchers.IO) {
                                PdfTools.organize(workDir(ctx), src, ops) { done = it }
                            }
                            val name = "${doc.name} (ruotato)"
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
                enabled = !working && source != null && (allPages || rangesText.isNotBlank()),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Ruota")
            }
        }
    }
}

@Composable
internal fun ToolChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        enabled = enabled,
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
