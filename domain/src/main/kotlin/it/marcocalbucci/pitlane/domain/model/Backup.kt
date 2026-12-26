package it.marcocalbucci.pitlane.domain.model

/** Versions written in the manifest of a backup. See `_ai/modello-dati.md`, "Formato del backup". */
object BackupFormat {
    const val FORMAT_VERSION = 1
    const val SCHEMA_VERSION = 1
}

/** What an export wrote. */
data class BackupExportSummary(
    /** Rows per table of `data.json`, logically deleted ones included. */
    val counts: Map<String, Int>,
    /** `file_name` of the attachments whose file was not on disk. */
    val missingAttachments: List<String>,
    val includesRides: Boolean,
)
