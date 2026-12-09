package it.lorefice.fabscan.ui.tools

import android.content.ClipData
import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.FilledTonalButton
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
import androidx.core.content.FileProvider
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Composable
fun PdfToJpgScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var dpi by remember { mutableStateOf(150) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }

    val treeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val src = source
        if (uri != null && src != null) {
            working = true
            done = 0
            scope.launch {
                try {
                    val outDir = File(ctx.cacheDir, "work/jpg-${UUID.randomUUID()}")
                    val files = withContext(Dispatchers.IO) {
                        PdfTools.toJpegs(src, doc.name, dpi, outDir) { done = it }
                    }
                    withContext(Dispatchers.IO) {
                        val resolver = ctx.contentResolver
                        val parent = DocumentsContract.buildDocumentUriUsingTree(
                            uri, DocumentsContract.getTreeDocumentId(uri)
                        )
                        files.forEach { file ->
                            val target = requireNotNull(
                                DocumentsContract.createDocument(resolver, parent, "image/jpeg", file.name)
                            ) { "Impossibile creare ${file.name} nella cartella scelta" }
                            requireNotNull(resolver.openOutputStream(target)).use { out ->
                                file.inputStream().use { it.copyTo(out) }
                            }
                        }
                    }
                    viewModel.message(
                        if (files.size == 1) "1 immagine salvata" else "${files.size} immagini salvate"
                    )
                } catch (e: Exception) {
                    viewModel.message(toolErrorMessage(e))
                } finally {
                    working = false
                }
            }
        }
    }

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Qualità", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolChip("Normale (150 dpi)", dpi == 150, !working) { dpi = 150 }
                ToolChip("Alta (220 dpi)", dpi == 220, !working) { dpi = 220 }
            }
            Text(
                "Ogni pagina diventa un'immagine JPG. Nessun documento viene creato nell'archivio.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ToolBottomBar {
            if (working) ToolProgress(done, pageCount)
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                onClick = { treeLauncher.launch(null) },
                enabled = !working && source != null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Salva in una cartella")
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val src = source ?: return@Button
                    working = true
                    done = 0
                    scope.launch {
                        try {
                            val dir = File(ctx.cacheDir, "share/jpg").apply {
                                deleteRecursively()
                                mkdirs()
                            }
                            val files = withContext(Dispatchers.IO) {
                                PdfTools.toJpegs(src, doc.name, dpi, dir) { done = it }
                            }
                            val uris = ArrayList(
                                files.map { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", it) }
                            )
                            val clip = ClipData.newRawUri(doc.name, uris[0])
                            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "image/jpeg"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                clipData = clip
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(send, "Condividi immagini"))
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
                Text("Condividi")
            }
        }
    }
}
