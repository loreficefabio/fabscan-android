package it.lorefice.fabscan.ui.tools

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import it.lorefice.fabscan.android.PdfMarkdown
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfMarkdownScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size

    var markdown by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(0) }

    LaunchedEffect(source) {
        val src = source ?: return@LaunchedEffect
        working = true
        done = 0
        try {
            val text = PdfMarkdown.extract(src) { done = it }
            if (text.isBlank()) {
                viewModel.message("Nessun testo riconosciuto")
            } else {
                markdown = text
            }
        } catch (e: Exception) {
            viewModel.message(toolErrorMessage(e))
        } finally {
            working = false
        }
    }

    val fileName = doc.name.filterNot { it in "/\\:*?\"<>|" || it.isISOControl() }.trim().ifEmpty { "Documento" }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val text = markdown
        if (uri != null && text != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(ctx.contentResolver.openOutputStream(uri)).use { out ->
                            out.write(text.toByteArray(Charsets.UTF_8))
                        }
                    }
                    viewModel.message("Markdown salvato")
                } catch (e: Exception) {
                    viewModel.message(toolErrorMessage(e))
                }
            }
        }
    }

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp, bottom = 8.dp))
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val text = markdown
            when {
                text != null -> {
                    Text(
                        text,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    )
                }
                working || source == null -> CircularProgressIndicator()
                else -> Text(
                    "Nessun testo da convertire.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ToolBottomBar {
            if (working) ToolProgress(done, pageCount)
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = { saveLauncher.launch("$fileName.md") },
                    enabled = !working && markdown != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Text("Salva .md")
                }
                Button(
                    onClick = {
                        val text = markdown ?: return@Button
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    val dir = File(ctx.cacheDir, "share/md").apply { mkdirs() }
                                    File(dir, "$fileName.md").apply { writeText(text) }
                                }
                                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/markdown"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                ctx.startActivity(Intent.createChooser(send, "Condividi Markdown"))
                            } catch (e: Exception) {
                                viewModel.message(toolErrorMessage(e))
                            }
                        }
                    },
                    enabled = !working && markdown != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Text("Condividi")
                }
                OutlinedButton(
                    onClick = {
                        markdown?.let {
                            clipboard.setText(AnnotatedString(it))
                            viewModel.message("Markdown copiato")
                        }
                    },
                    enabled = !working && markdown != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Text("Copia")
                }
            }
        }
    }
}
