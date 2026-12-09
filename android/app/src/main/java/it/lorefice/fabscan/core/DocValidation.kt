package it.lorefice.fabscan.core

import java.io.File

/**
 * Controlli di sicurezza sui dati di un documento. Un `doc.json` che arriva da una copia di sicurezza (file
 * esterno) non è fidato: l'id e i nomi dei file vengono usati per comporre percorsi e per cancellare cartelle,
 * quindi devono essere semplici nomi, mai percorsi.
 */
object DocValidation {
    private val ID = Regex("^[A-Za-z0-9-]{1,64}$")
    private val PAGE_FILE = Regex("^pages/[A-Za-z0-9-]{1,64}[.]jpg$")

    fun isSafeId(id: String): Boolean = ID.matches(id)

    fun isSafePageFile(file: String): Boolean = PAGE_FILE.matches(file)

    /** Vero se il documento sta nella cartella [dirName] e non contiene percorsi anomali. */
    fun isSafe(doc: ScanDocument, dirName: String): Boolean =
        isSafeId(doc.id) && doc.id == dirName && doc.pages.all { isSafePageFile(it.file) }

    /** Il file [child] risolto sta davvero dentro [parent] (dopo aver seguito eventuali "..")? */
    fun isInside(parent: File, child: File): Boolean =
        child.canonicalPath.startsWith(parent.canonicalPath + File.separator)
}
