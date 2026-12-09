package it.lorefice.fabscan.ui.tools

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.PdfOpenException
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import it.lorefice.fabscan.ui.shimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

internal fun workDir(ctx: Context): File = File(ctx.cacheDir, "work").apply { mkdirs() }

internal fun toolErrorMessage(e: Exception): String = when (e) {
    is PdfOpenException -> "Impossibile aprire questo PDF: ${e.message}"
    else -> e.message ?: "Operazione non riuscita"
}

internal fun formatSize(bytes: Long): String =
    if (bytes >= 1_000_000) String.format(Locale.ITALY, "%.1f MB", bytes / 1_000_000.0)
    else String.format(Locale.ITALY, "%.0f KB", bytes / 1000.0)

@Composable
internal fun rememberSourcePdf(viewModel: AppViewModel, doc: ScanDocument): File? {
    var source by remember(doc.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(doc.id) {
        source = runCatching {
            PdfOps.sourcePdf(viewModel.getApplication<Application>(), viewModel.store, viewModel.renderer, doc)
        }.getOrNull()
    }
    return source
}

@Composable
internal fun ToolDocumentHeader(
    viewModel: AppViewModel,
    doc: ScanDocument,
    source: File?,
    modifier: Modifier = Modifier,
) {
    var thumb by remember(doc.id, doc.updatedAt) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(doc.id, doc.updatedAt) {
        thumb = withContext(Dispatchers.IO) {
            runCatching {
                val file = viewModel.store.thumbFile(doc)
                val existing = BitmapFactory.decodeFile(file.absolutePath)
                if (existing != null) return@runCatching existing
                if (doc.kind != DocKind.PDF) return@runCatching null
                val rendered = PdfOps.renderPage(viewModel.store.pdfFile(doc), 0, 360)
                runCatching {
                    FileOutputStream(file).use { rendered.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                }
                rendered
            }.getOrNull()
        }
    }
    val pageCount = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("tool_doc_header"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val bitmap = thumb
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(width = 36.dp, height = 48.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .shimmer()
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    doc.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(2.dp))
                val size = source?.length() ?: 0L
                Text(
                    buildString {
                        append(if (pageCount == 1) "1 pagina" else "$pageCount pagine")
                        if (size > 0) append(" · ${formatSize(size)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ToolProgress(done: Int, total: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        LinearProgressIndicator(
            progress = { if (total > 0) done.toFloat() / total else 0f },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Pagina $done di $total",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ToolBottomBar(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            content = content,
        )
    }
}
