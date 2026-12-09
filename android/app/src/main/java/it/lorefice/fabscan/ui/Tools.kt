package it.lorefice.fabscan.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolGroup(val label: String) {
    CREA("Crea"),
    LAVORA("Lavora sui PDF"),
    ESPORTA("Esporta"),
    PAGINE("Pagine"),
    MIGLIORA("Migliora"),
    FIRMA_MODIFICA("Firma e modifica"),
}

data class Tool(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val group: ToolGroup,
    val panelGroup: ToolGroup?,
    val needsDocument: Boolean,
    val available: Boolean,
)

val allTools = listOf(
    Tool(
        id = "scan",
        title = "Scansiona",
        description = "Dalla fotocamera",
        icon = Icons.Filled.DocumentScanner,
        group = ToolGroup.CREA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "quick_scan",
        title = "Scansione rapida",
        description = "Scansiona e condividi subito",
        icon = Icons.Filled.Bolt,
        group = ToolGroup.CREA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "idcard",
        title = "Documento d'identità",
        description = "Fronte e retro su un foglio",
        icon = Icons.Filled.Badge,
        group = ToolGroup.CREA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "passport",
        title = "Passaporto",
        description = "Pagina dei dati su un foglio",
        icon = Icons.Filled.Book,
        group = ToolGroup.CREA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "images",
        title = "Immagini in PDF",
        description = "Dalla galleria",
        icon = Icons.Filled.PhotoLibrary,
        group = ToolGroup.CREA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "import_pdf",
        title = "Importa PDF",
        description = "Dal selettore file",
        icon = Icons.Filled.PictureAsPdf,
        group = ToolGroup.CREA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "merge",
        title = "Unisci",
        description = "Unisci documenti",
        icon = Icons.AutoMirrored.Filled.MergeType,
        group = ToolGroup.LAVORA,
        panelGroup = null,
        needsDocument = false,
        available = true,
    ),
    Tool(
        id = "split",
        title = "Dividi",
        description = "Separa le pagine",
        icon = Icons.Filled.ContentCut,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.PAGINE,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "compress",
        title = "Comprimi",
        description = "Riduci il peso",
        icon = Icons.Filled.Compress,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.MIGLIORA,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "rotate",
        title = "Ruota",
        description = "Ruota una o più pagine",
        icon = Icons.AutoMirrored.Filled.RotateRight,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.PAGINE,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "organize",
        title = "Organizza",
        description = "Riordina, elimina, duplica",
        icon = Icons.Filled.Reorder,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.PAGINE,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "crop",
        title = "Ritaglia",
        description = "Ritaglia le pagine",
        icon = Icons.Filled.Crop,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.PAGINE,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "firma",
        title = "Firma",
        description = "Aggiungi una firma",
        icon = Icons.Filled.Draw,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.FIRMA_MODIFICA,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "modifica",
        title = "Modifica",
        description = "Testo, disegni, immagini",
        icon = Icons.Filled.EditNote,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.FIRMA_MODIFICA,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "ocr",
        title = "Testo OCR",
        description = "Testo ricercabile",
        icon = Icons.Filled.TextFields,
        group = ToolGroup.LAVORA,
        panelGroup = ToolGroup.MIGLIORA,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "pdf_jpg",
        title = "PDF in JPG",
        description = "Pagine come immagini",
        icon = Icons.Filled.Image,
        group = ToolGroup.ESPORTA,
        panelGroup = ToolGroup.ESPORTA,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "pdf_markdown",
        title = "PDF in Markdown",
        description = "Testo in formato .md",
        icon = Icons.Filled.TextSnippet,
        group = ToolGroup.ESPORTA,
        panelGroup = ToolGroup.ESPORTA,
        needsDocument = true,
        available = true,
    ),
    Tool(
        id = "protect",
        title = "Proteggi con password",
        description = "Si apre solo con password",
        icon = Icons.Filled.Lock,
        group = ToolGroup.ESPORTA,
        panelGroup = ToolGroup.ESPORTA,
        needsDocument = true,
        available = true,
    ),
)

val sectionGroups = listOf(ToolGroup.CREA, ToolGroup.LAVORA, ToolGroup.ESPORTA)
val panelGroups = listOf(ToolGroup.PAGINE, ToolGroup.MIGLIORA, ToolGroup.FIRMA_MODIFICA, ToolGroup.ESPORTA)

fun toolsInGroup(group: ToolGroup): List<Tool> = allTools.filter { it.group == group }

fun toolsInPanelGroup(group: ToolGroup): List<Tool> = allTools.filter { it.panelGroup == group }

fun toolById(id: String): Tool? = allTools.find { it.id == id }
