package it.lorefice.fabscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import it.lorefice.fabscan.core.IdCardSize
import it.lorefice.fabscan.core.IdCardType

/**
 * Scelta del tipo di documento, della dimensione e se serve anche il retro.
 * Per il [passport] si scansiona solo la pagina dei dati, quindi non si chiede il tipo né il retro.
 */
@Composable
internal fun IdCardSetupDialog(
    passport: Boolean,
    onDismiss: () -> Unit,
    onStart: (IdCardType, IdCardSize, Boolean) -> Unit,
) {
    var type by remember(passport) { mutableStateOf(if (passport) IdCardType.PASSAPORTO else IdCardType.CARTA_IDENTITA) }
    var size by remember { mutableStateOf(IdCardSize.REALE) }
    var withBack by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (passport) "Passaporto" else "Documento d'identità") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (passport) {
                        "Si scansiona la pagina con la foto e i dati: FabScan la mette su un foglio A4 a dimensione reale."
                    } else {
                        "Si scansionano fronte e retro uno alla volta e FabScan li mette sulla stessa pagina A4, come una fotocopia."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!passport) {
                    Text("Documento", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IdCardType.entries.filter { it != IdCardType.PASSAPORTO }.forEach {
                            FilterChip(selected = type == it, onClick = { type = it }, label = { Text(it.label) })
                        }
                    }
                }
                Text("Dimensione sul foglio", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IdCardSize.entries.forEach {
                        FilterChip(selected = size == it, onClick = { size = it }, label = { Text(it.label) })
                    }
                }
                if (!passport) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = withBack, onClick = { withBack = true }, label = { Text("Fronte e retro") })
                        FilterChip(selected = !withBack, onClick = { withBack = false }, label = { Text("Solo fronte") })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(type, size, !passport && withBack) }, modifier = Modifier.testTag("idcard_start")) {
                Text(if (passport) "Scansiona la pagina" else "Scansiona il fronte")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

@Composable
internal fun IdCardBackDialog(onDismiss: () -> Unit, onContinue: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fronte acquisito") },
        text = { Text("Ora gira il documento e scansiona il retro.") },
        confirmButton = {
            TextButton(onClick = onContinue, modifier = Modifier.testTag("idcard_back")) { Text("Scansiona il retro") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

/** Richiesta della password di un PDF protetto. La password non viene salvata. */
@Composable
internal fun PasswordDialog(
    name: String,
    wrong: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var password by remember(name, wrong) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PDF protetto") },
        text = {
            Column {
                Text("«$name» si apre con una password. Se la scrivi, nell'archivio entra una copia senza protezione.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Password") },
                    isError = wrong,
                    supportingText = { if (wrong) Text("Password errata, riprova") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("pdf_password"),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.isNotEmpty()) { Text("Sblocca") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}
