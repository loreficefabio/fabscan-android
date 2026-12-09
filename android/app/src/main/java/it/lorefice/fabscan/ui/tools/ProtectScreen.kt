package it.lorefice.fabscan.ui.tools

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.android.Exporter
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.ScanDocument
import it.lorefice.fabscan.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Crea una copia del PDF che si apre solo con una password. La copia non entra nell'archivio (Android non
 * saprebbe mostrarla): si salva in una cartella o si condivide. La password non viene salvata da nessuna parte.
 */
@Composable
fun ProtectScreen(
    viewModel: AppViewModel,
    doc: ScanDocument,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = rememberSourcePdf(viewModel, doc)

    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<File?>(null) }
    val fileName = Exporter.pdfFileName("${doc.name} (protetto)")

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = result
        if (uri != null && file != null) {
            scope.launch {
                try {
                    Exporter.writeTo(ctx, uri) { out ->
                        withContext(Dispatchers.IO) { file.inputStream().use { it.copyTo(out) } }
                    }
                    viewModel.message("PDF protetto salvato")
                } catch (e: Exception) {
                    viewModel.message(toolErrorMessage(e))
                }
            }
        }
    }

    val mismatch = confirm.isNotEmpty() && confirm != password
    val ready = password.length >= 4 && password == confirm

    Column(modifier) {
        ToolDocumentHeader(viewModel, doc, source, Modifier.padding(top = 8.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (result == null) {
                Text(
                    "Il PDF si aprirà solo con la password che scegli (cifratura AES a 256 bit). " +
                        "Se la dimentichi non c'è modo di recuperarla: l'originale resta nell'archivio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation()
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    enabled = !working,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("protect_password"),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text("Ripeti la password") },
                    singleLine = true,
                    enabled = !working,
                    isError = mismatch,
                    supportingText = {
                        when {
                            mismatch -> Text("Le due password sono diverse")
                            password.isNotEmpty() && password.length < 4 -> Text("Almeno 4 caratteri")
                        }
                    },
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("protect_confirm"),
                )
                TextButton(onClick = { visible = !visible }) {
                    Text(if (visible) "Nascondi password" else "Mostra password")
                }
            } else {
                Text("Fatto: «$fileName» è protetto.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Salvalo in una cartella o condividilo. Non viene aggiunto all'archivio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ToolBottomBar {
            val file = result
            if (file == null) {
                Button(
                    onClick = {
                        val src = source ?: return@Button
                        val chosen = password
                        working = true
                        scope.launch {
                            try {
                                result = withContext(Dispatchers.IO) { PdfTools.protect(workDir(ctx), src, chosen) }
                                password = ""
                                confirm = ""
                            } catch (e: Exception) {
                                viewModel.message(toolErrorMessage(e))
                            } finally {
                                working = false
                            }
                        }
                    },
                    enabled = !working && ready && source != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("protect_go"),
                ) {
                    Text("Proteggi")
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { saveLauncher.launch(fileName) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text("Salva") }
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    val shareFile = withContext(Dispatchers.IO) {
                                        Exporter.shareFile(ctx, "${doc.name} (protetto)").also { file.copyTo(it, overwrite = true) }
                                    }
                                    ctx.startActivity(Exporter.shareIntent(ctx, shareFile, doc.name))
                                } catch (e: Exception) {
                                    viewModel.message(toolErrorMessage(e))
                                }
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text("Condividi") }
                }
            }
        }
    }
}
