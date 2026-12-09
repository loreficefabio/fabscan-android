package it.lorefice.fabscan.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.PageRanges
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SplitMode { INTERVALS, EVERY_PAGE, EVERY_N }

@Composable
fun SplitScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var mode by remember { mutableStateOf(SplitMode.INTERVALS) }
    var rangesText by remember { mutableStateOf("") }
    var nText by remember { mutableStateOf("2") }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }

    var parseError: String? = null
    val ranges: List<IntRange>? = when (mode) {
        SplitMode.EVERY_PAGE -> PageRanges.everyN(pageCount, 1)
        SplitMode.EVERY_N -> nText.toIntOrNull()?.takeIf { it >= 1 }?.let { PageRanges.everyN(pageCount, it) }
        SplitMode.INTERVALS -> try {
            PageRanges.parse(rangesText, pageCount)
        } catch (e: IllegalArgumentException) {
            parseError = e.message
            null
        }
    }
    val totalPages = ranges?.sumOf { it.last - it.first + 1 } ?: 0

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Come dividere?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolChip("Per intervalli", mode == SplitMode.INTERVALS, !working) { mode = SplitMode.INTERVALS }
                ToolChip("Ogni pagina", mode == SplitMode.EVERY_PAGE, !working) { mode = SplitMode.EVERY_PAGE }
                ToolChip("Ogni N pagine", mode == SplitMode.EVERY_N, !working) { mode = SplitMode.EVERY_N }
            }
            when (mode) {
                SplitMode.INTERVALS -> OutlinedTextField(
                    value = rangesText,
                    onValueChange = { rangesText = it },
                    label = { Text("Intervalli") },
                    supportingText = if (rangesText.isBlank()) {
                        { Text("Esempio: 1-3, 5, 9-", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        parseError?.let { err ->
                            { Text(err, color = MaterialTheme.colorScheme.error) }
                        }
                    },
                    isError = parseError != null && rangesText.isNotBlank(),
                    enabled = !working,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SplitMode.EVERY_N -> OutlinedTextField(
                    value = nText,
                    onValueChange = { nText = it },
                    label = { Text("Pagine per documento") },
                    enabled = !working,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                SplitMode.EVERY_PAGE -> Unit
            }
            if (ranges != null) {
                Text(
                    if (ranges.size == 1) "Verrà creato 1 documento"
                    else "Verranno creati ${ranges.size} documenti",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ToolBottomBar {
            if (working) ToolProgress(done, totalPages)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    val parts = ranges ?: return@Button
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val files = withContext(Dispatchers.IO) {
                                PdfTools.split(workDir(ctx), src, parts) { done = it }
                            }
                            val items = files.mapIndexed { i, file -> file to "${doc.name} (parte ${i + 1})" }
                            viewModel.createPdfs(items) { ids ->
                                viewModel.message(
                                    if (ids.size == 1) "Documento creato" else "Creati ${ids.size} documenti"
                                )
                                onDone(ids)
                            }
                        } catch (e: Exception) {
                            viewModel.message(toolErrorMessage(e))
                        } finally {
                            working = false
                        }
                    }
                },
                enabled = !working && source != null && ranges != null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Dividi")
            }
        }
    }
}
