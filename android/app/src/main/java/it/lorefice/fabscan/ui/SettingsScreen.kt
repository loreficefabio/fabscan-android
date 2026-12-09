package it.lorefice.fabscan.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.lorefice.fabscan.BuildConfig
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.core.Trash
import it.lorefice.fabscan.ui.tools.formatSize
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALY)

private fun formatDay(epochMs: Long): String =
    dayFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

/** Copia di sicurezza, spazio occupato, cestino e informazioni sull'app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: AppViewModel, onBack: () -> Unit) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val trash by viewModel.trash.collectAsStateWithLifecycle()
    var report by remember { mutableStateOf<StorageReport?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var deleteForever by remember { mutableStateOf<ScanDocument?>(null) }
    var lastBackup by remember { mutableStateOf(viewModel.lastBackupAt()) }

    // Si ricalcola lo spazio ogni volta che cambia l'elenco (eliminazioni, ripristini, copie).
    LaunchedEffect(documents, trash) { report = viewModel.storageReport() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
            lastBackup = System.currentTimeMillis()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importBackup(uri) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = { Text("Archivio e impostazioni") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("Copia di sicurezza") {
                Text(
                    "Un solo file con tutti i documenti (cestino compreso) e le firme. Salvalo su Drive o dove vuoi: " +
                        "se cambi telefono o reinstalli l'app lo ripristini qui.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    lastBackup?.let { "Ultima copia: ${formatDay(it)}" } ?: "Nessuna copia fatta finora",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportLauncher.launch("FabScan-copia-${LocalDate.now()}.zip") },
                        enabled = documents.isNotEmpty() || trash.isNotEmpty(),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("backup_export"),
                    ) { Text("Salva copia") }
                    FilledTonalButton(
                        onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("backup_import"),
                    ) { Text("Ripristina") }
                }
                Text(
                    "Ripristinando si aggiunge ciò che manca: i documenti già presenti non vengono toccati.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section("Spazio occupato") {
                val r = report
                if (r == null) {
                    Text("Calcolo in corso…", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(
                        "Totale: ${formatSize(r.totalBytes)}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("storage_total"),
                    )
                    if (r.heaviest.isNotEmpty()) {
                        Text(
                            "I più pesanti",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        r.heaviest.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (item.doc.deletedAt != null) "nel cestino" else formatDay(item.doc.updatedAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(formatSize(item.bytes), style = MaterialTheme.typography.titleSmall)
                                if (item.doc.deletedAt == null) {
                                    TextButton(onClick = { viewModel.delete(item.doc.id) }) { Text("Cestina") }
                                }
                            }
                        }
                    }
                }
            }

            Section("Cestino") {
                if (trash.isEmpty()) {
                    Text(
                        "Vuoto. I documenti eliminati restano qui ${Trash.RETENTION_DAYS} giorni, poi spariscono.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val now = System.currentTimeMillis()
                    trash.forEach { doc ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Sparisce tra ${Trash.daysLeft(doc, now)} giorni",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row {
                                TextButton(
                                    onClick = { viewModel.restore(doc.id) },
                                    modifier = Modifier.testTag("trash_restore_${doc.id}"),
                                ) { Text("Ripristina") }
                                Spacer(Modifier.width(4.dp))
                                TextButton(onClick = { deleteForever = doc }) {
                                    Text("Elimina per sempre", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    TextButton(onClick = { confirmEmpty = true }, modifier = Modifier.testTag("trash_empty")) {
                        Text("Svuota il cestino", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Section("Informazioni") {
                Text("FabScan ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Versione interna ${BuildConfig.VERSION_CODE} · compilata il ${BuildConfig.BUILD_DATE}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("about_version"),
                )
                Text(
                    "Tutto resta sul telefono: l'app non ha accesso a internet e non invia dati a nessuno.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmEmpty) {
        ConfirmDialog(
            text = "Eliminare per sempre tutti i ${trash.size} documenti del cestino? Non si può annullare.",
            confirmLabel = "Svuota",
            onDismiss = { confirmEmpty = false },
            onConfirm = { viewModel.emptyTrash(); confirmEmpty = false },
        )
    }
    deleteForever?.let { doc ->
        ConfirmDialog(
            text = "Eliminare per sempre «${doc.name}»? Non si può annullare.",
            onDismiss = { deleteForever = null },
            onConfirm = { viewModel.deleteForever(doc.id); deleteForever = null },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
