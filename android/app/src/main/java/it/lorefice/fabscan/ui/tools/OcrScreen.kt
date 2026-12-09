package it.lorefice.fabscan.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OcrScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Durata indicativa: circa 2 secondi a pagina",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Rende il testo selezionabile e cercabile. Le pagine restano identiche all'originale: si aggiunge solo il testo invisibile, e le pagine che hanno già testo non vengono toccate.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ToolBottomBar {
            if (working) ToolProgress(done, pageCount)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val outcome = withContext(Dispatchers.IO) {
                                PdfTools.ocr(ctx, src) { done = it }
                            }
                            val name = "${doc.name} (OCR)"
                            viewModel.createPdfs(listOf(outcome.file to name)) { ids ->
                                viewModel.message(
                                    if (outcome.skippedPages > 0) {
                                        "Testo aggiunto a ${outcome.ocrPages} pagine (le altre ${outcome.skippedPages} avevano già testo)"
                                    } else {
                                        "Documento «$name» creato"
                                    }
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
                enabled = !working && source != null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Avvia OCR")
            }
        }
    }
}
