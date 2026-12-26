package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.BackupExportSummary
import java.io.OutputStream

interface BackupExporter {
    /**
     * Writes a ZIP backup (format v1) of the whole database and of the attachment files to [output],
     * which is always closed. The database is read as a single consistent snapshot and not modified.
     *
     * A missing attachment file does not stop the export: it is listed in the summary. Any other
     * error is rethrown; what was written has no manifest and must be discarded by the caller.
     */
    suspend fun export(output: OutputStream, appVersion: String): BackupExportSummary
}
