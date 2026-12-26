package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.BackupImportOutcome
import it.marcocalbucci.pitlane.domain.model.BackupInspection
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import java.io.InputStream

/**
 * Import of a backup by replacement. Every function always closes its input and rethrows the errors
 * in reading it or in writing.
 */
interface BackupImporter {
    /** Reads and validates a backup. Nothing is written: neither the database nor the files. */
    suspend fun inspect(input: InputStream): BackupInspection

    /** What [replace] would do now. Writes nothing. */
    suspend fun preview(input: InputStream, activeMotorcycleId: String?): BackupImportOutcome

    /**
     * Replaces the active motorcycle, if the backup has it, adds the motorcycles that are not on the
     * device and leaves the others alone. The database is written in one transaction; the attachment
     * files are moved in place after it. [systemFolderNames] are used only for a motorcycle that
     * would otherwise be left without its system folders.
     */
    suspend fun replace(
        input: InputStream,
        activeMotorcycleId: String?,
        systemFolderNames: SystemFolderNames,
    ): BackupImportOutcome
}
