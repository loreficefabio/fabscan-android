package it.lorefice.fabscan.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.vector.ImageVector
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.lorefice.fabscan.R
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.DocKind
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.core.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val thumbCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>): Boolean = size > 24
}

private val archiveDateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ITALY)

private fun formatUpdatedAt(epochMs: Long): String =
    archiveDateFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

@Composable
private fun rememberThumb(store: ArchiveStore, doc: ScanDocument): Bitmap? {
    val key = "${doc.id}:${doc.updatedAt}"
    var bitmap by remember(key) { mutableStateOf(thumbCache[key]) }
    LaunchedEffect(key) {
        if (bitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(store.thumbFile(doc).absolutePath) }.getOrNull()
            }
            if (loaded != null) {
                thumbCache[key] = loaded
                bitmap = loaded
            }
        }
    }
    return bitmap
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
    viewModel: AppViewModel,
    onOpen: (String) -> Unit,
    onScan: () -> Unit,
    onQuickScan: () -> Unit,
    onIdCard: () -> Unit,
    onPassport: () -> Unit,
    onImagesToPdf: () -> Unit,
    onShare: (ScanDocument) -> Unit,
    onSave: (ScanDocument) -> Unit,
    onSettings: () -> Unit,
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val backupDue by viewModel.backupDue.collectAsStateWithLifecycle()
    val listState = rememberLazyGridState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val cascade = rememberCascadeState()
    var renameTarget by remember { mutableStateOf<ScanDocument?>(null) }
    var deleteTarget by remember { mutableStateOf<ScanDocument?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = menuOpen) { menuOpen = false }
    val scanActions = listOf(
        ScanAction("fab_menu_normal", "Pagine normali", Icons.Filled.DocumentScanner, onScan),
        ScanAction("fab_menu_id", "Documento d'identità", Icons.Filled.Badge, onIdCard),
        ScanAction("fab_menu_passport", "Passaporto", Icons.Filled.Book, onPassport),
        ScanAction("fab_menu_quick", "Scansione rapida e condividi", Icons.Filled.Bolt, onQuickScan),
    )

    val fabExpanded by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            MediumTopAppBar(
                title = { Text("FabScan") },
                actions = {
                    IconButton(onClick = onSettings, modifier = Modifier.testTag("archive_settings")) {
                        Icon(Icons.Filled.Settings, contentDescription = "Archivio e impostazioni")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.mediumTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ScanMenuFab(
                expanded = fabExpanded,
                open = menuOpen,
                onToggle = { menuOpen = !menuOpen },
                actions = scanActions,
                onAction = { action ->
                    menuOpen = false
                    action.onClick()
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
        if (documents.isEmpty()) {
            EmptyState(
                modifier = Modifier.fillMaxSize().padding(padding),
                onImagesToPdf = onImagesToPdf,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(340.dp),
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 150.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (backupDue) {
                    item(key = "backup-reminder", span = { GridItemSpan(maxLineSpan) }) {
                        BackupReminder(onOpen = onSettings, onLater = viewModel::snoozeBackupReminder)
                    }
                }
                itemsIndexed(documents, key = { _, doc -> doc.id }) { index, doc ->
                    CascadeItem(
                        cascade,
                        itemKey = doc.id,
                        index = index,
                        modifier = Modifier.animateItem(),
                    ) {
                        DocumentCard(
                            doc = doc,
                            store = viewModel.store,
                            onOpen = { onOpen(doc.id) },
                            onRename = { renameTarget = doc },
                            onShare = { onShare(doc) },
                            onSave = { onSave(doc) },
                            onDelete = { deleteTarget = doc },
                        )
                    }
                }
            }
        }
        if (menuOpen) {
            // Tocco fuori dal menu = chiusura.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { menuOpen = false },
                    )
                    .testTag("fab_scrim")
            )
        }
        }
    }

    renameTarget?.let { doc ->
        NameDialog(
            title = "Rinomina documento",
            initial = doc.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.rename(doc.id, name)
                renameTarget = null
            },
        )
    }
    deleteTarget?.let { doc ->
        ConfirmDialog(
            text = "Spostare «${doc.name}» nel cestino? Resta recuperabile per ${Trash.RETENTION_DAYS} giorni.",
            confirmLabel = "Sposta",
            onDismiss = { deleteTarget = null },
            onConfirm = {
                viewModel.delete(doc.id)
                deleteTarget = null
            },
        )
    }
}

@Composable
private fun ScanMenuFab(
    expanded: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    actions: List<ScanAction>,
    onAction: (ScanAction) -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    var entered by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        if (!entered) {
            delay(300)
            entered = true
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.6f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "fabScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(200),
        label = "fabAlpha",
    )
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        },
    ) {
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(160)) + expandVertically(tween(220), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Bottom),
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                actions.forEach { action ->
                    ExtendedFloatingActionButton(
                        onClick = { onAction(action) },
                        icon = { Icon(action.icon, contentDescription = null) },
                        text = { Text(action.label) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .testTag(action.tag)
                            .semantics { contentDescription = action.label },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onToggle,
            expanded = expanded || open,
            icon = {
                Icon(
                    if (open) Icons.Filled.Close else Icons.Filled.DocumentScanner,
                    contentDescription = if (open) "Chiudi il menu" else null,
                )
            },
            text = { Text("Scansiona") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
            modifier = Modifier.testTag("fab_scan"),
        )
    }
}

private class ScanAction(val tag: String, val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun EmptyState(
    modifier: Modifier = Modifier,
    onImagesToPdf: () -> Unit,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(R.drawable.fabscan_logo),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text("Nessun documento", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tocca «Scansiona» in basso per scegliere cosa scansionare, oppure trasforma delle foto in PDF.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        FilledTonalButton(
            onClick = onImagesToPdf,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Immagini in PDF")
        }
    }
}

@Composable
private fun DocumentCard(
    doc: ScanDocument,
    store: ArchiveStore,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        modifier = Modifier.testTag("doc_card_${doc.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val thumb = rememberThumb(store, doc)
            Crossfade(targetState = thumb, label = "thumb") { bitmap ->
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
                    formatUpdatedAt(doc.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val count = if (doc.kind == DocKind.PDF) doc.pageCount else doc.pages.size
                    Text(
                        if (count == 1) "1 pagina" else "$count pagine",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            if (doc.kind == DocKind.PDF) "PDF" else "Scansione",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("doc_menu_${doc.id}")) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Opzioni documento")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Rinomina") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Condividi") },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                        onClick = { menuOpen = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text("Salva") },
                        leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                        onClick = { menuOpen = false; onSave() },
                    )
                    DropdownMenuItem(
                        text = { Text("Sposta nel cestino", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
internal fun NameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Nome") },
                modifier = Modifier.testTag("rename_field"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("Salva") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

@Composable
internal fun ConfirmDialog(
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmLabel: String = "Elimina",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conferma") },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

@Composable
private fun BackupReminder(onOpen: () -> Unit, onLater: () -> Unit) {
    Card(
        modifier = Modifier.testTag("backup_reminder"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Fai una copia dei tuoi documenti", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "I documenti stanno solo su questo telefono: se lo cambi o disinstalli l'app, si perdono. " +
                    "Una copia in un file si salva su Drive o dove vuoi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onLater) { Text("Più tardi") }
                TextButton(onClick = onOpen) { Text("Fai la copia") }
            }
        }
    }
}
