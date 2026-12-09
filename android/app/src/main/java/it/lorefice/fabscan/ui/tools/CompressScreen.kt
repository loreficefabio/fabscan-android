package it.lorefice.fabscan.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.CompressionEstimate
import it.lorefice.fabscan.core.CompressionLevel
import it.lorefice.fabscan.core.CompressionTarget
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val levelLabels = listOf(
    Triple(CompressionLevel.LEGGERA, "Leggera", "150 dpi · riduzione moderata, qualità alta"),
    Triple(CompressionLevel.MEDIA, "Media", "110 dpi · buon compromesso tra peso e qualità"),
    Triple(CompressionLevel.FORTE, "Forte", "80 dpi · massima riduzione, qualità più bassa"),
)

@Composable
fun CompressScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
    onDone: (List<String>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var level by remember { mutableStateOf(CompressionLevel.MEDIA) }
    var byTarget by remember { mutableStateOf(false) }
    var targetText by remember { mutableStateOf("2") }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }
    var trial by remember { mutableStateOf(0) }
    val targetMb = targetText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    var imagePages by remember(doc.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(source) {
        val src = source ?: return@LaunchedEffect
        imagePages = withContext(Dispatchers.IO) {
            runCatching { PdfOps.imagePageCount(src) }.getOrNull()
        }
    }

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !byTarget,
                    onClick = { byTarget = false },
                    enabled = !working,
                    label = { Text("Per livello") },
                    modifier = Modifier.testTag("compress_mode_level"),
                )
                FilterChip(
                    selected = byTarget,
                    onClick = { byTarget = true },
                    enabled = !working,
                    label = { Text("Dimensione massima") },
                    modifier = Modifier.testTag("compress_mode_target"),
                )
            }
            if (byTarget) {
                Text("Quanto deve pesare al massimo?", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1", "2", "5", "10").forEach { mb ->
                        FilterChip(
                            selected = targetText == mb,
                            onClick = { targetText = mb },
                            enabled = !working,
                            label = { Text("$mb MB") },
                        )
                    }
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6) },
                    label = { Text("Megabyte") },
                    singleLine = true,
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("compress_target_field"),
                )
                Text(
                    "FabScan prova da sola qualità e risoluzione, dalla migliore alla più leggera, e sceglie " +
                        "la più fedele che sta sotto il limite (al massimo ${CompressionTarget.maxTrials()} prove). " +
                        "Utile per email e portali con un tetto di peso.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val src = source
                if (src != null) {
                    Text(
                        "Ora pesa ${formatSize(src.length())}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            } else Text("Quanto comprimere?", style = MaterialTheme.typography.titleMedium)
            if (!byTarget) levelLabels.forEach { (value, title, description) ->
                val selected = level == value
                Card(
                    onClick = { level = value },
                    enabled = !working,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val pagesWithImages = imagePages
                        val src = source
                        if (pagesWithImages != null && src != null) {
                            Spacer(Modifier.height(4.dp))
                            val estimate = CompressionEstimate.estimatedBytes(
                                src.length(), pageCount, pagesWithImages, value,
                            )
                            if (estimate != null) {
                                Text(
                                    "≈ ${formatSize(estimate)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Text(
                                    "poco effetto su questo documento",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        ToolBottomBar {
            if (working) {
                if (byTarget) {
                    Text(
                        "Prova $trial di al più ${CompressionTarget.maxTrials()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                ToolProgress(done, pageCount)
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    if (byTarget) {
                        val mb = targetMb ?: return@Button
                        val limit = (mb * 1_000_000).toLong()
                        if (src.length() <= limit) {
                            viewModel.message("Il PDF pesa già ${formatSize(src.length())}: è sotto il limite")
                            return@Button
                        }
                        working = true
                        done = 0
                        trial = 0
                        scope.launch {
                            try {
                                val tried = HashMap<Int, java.io.File>()
                                val outcome = withContext(Dispatchers.IO) {
                                    CompressionTarget.search(CompressionTarget.ladder.size, limit) { index ->
                                        trial++
                                        done = 0
                                        val file = PdfTools.compress(workDir(ctx), src, CompressionTarget.ladder[index]) { done = it }
                                        tried[index] = file
                                        file.length()
                                    }
                                }
                                val best = tried[outcome.index]
                                withContext(Dispatchers.IO) { tried.filterKeys { it != outcome.index }.values.forEach { it.delete() } }
                                if (best == null || best.length() >= src.length()) {
                                    withContext(Dispatchers.IO) { best?.delete() }
                                    viewModel.message("Non si riesce a ridurre questo PDF: nessuna modifica")
                                } else {
                                    val name = "${doc.name} (compresso)"
                                    viewModel.createPdfs(listOf(best to name)) { ids ->
                                        viewModel.message(
                                            if (outcome.fits) {
                                                "Da ${formatSize(src.length())} a ${formatSize(outcome.size)} (limite ${formatSize(limit)})"
                                            } else {
                                                "Il limite ${formatSize(limit)} non è raggiungibile: ridotto al minimo, ${formatSize(outcome.size)}"
                                            }
                                        )
                                        onDone(ids)
                                    }
                                }
                            } catch (e: Exception) {
                                viewModel.message(toolErrorMessage(e))
                            } finally {
                                working = false
                            }
                        }
                        return@Button
                    }
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfTools.compress(workDir(ctx), src, level) { done = it }
                            }
                            val before = src.length()
                            val after = out.length()
                            if (after >= before) {
                                withContext(Dispatchers.IO) { out.delete() }
                                viewModel.message("Il PDF non è più piccolo dell'originale: nessuna modifica")
                            } else {
                                val percent = ((before - after) * 100.0 / before).roundToInt()
                                val name = "${doc.name} (compresso)"
                                viewModel.createPdfs(listOf(out to name)) { ids ->
                                    viewModel.message(
                                        "Da ${formatSize(before)} a ${formatSize(after)} (−$percent%)"
                                    )
                                    onDone(ids)
                                }
                            }
                        } catch (e: Exception) {
                            viewModel.message(toolErrorMessage(e))
                        } finally {
                            working = false
                        }
                    }
                },
                enabled = !working && source != null && (!byTarget || targetMb != null),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("compress_go"),
            ) {
                Text(
                    if (byTarget && targetMb != null) {
                        "Comprimi a ${formatSize((targetMb * 1_000_000).toLong())} al massimo"
                    } else {
                        "Comprimi"
                    }
                )
            }
        }
    }
}
