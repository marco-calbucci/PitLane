package it.marcocalbucci.pitlane.domain.model

import java.time.Instant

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

/** What a backup that passed the validation contains. */
data class BackupInfo(
    val appVersion: String,
    val exportedAt: Instant,
    val includesRides: Boolean,
    /** Rows per table of `data.json`, logically deleted ones included. */
    val counts: Map<String, Int>,
    /** `file_name` of the attachments the backup was made without. */
    val missingAttachments: List<String>,
)

enum class BackupProblemReason {
    /** A part of the file (table, manifest field) is absent or has the wrong shape. */
    Structure,
    MissingValue,
    WrongType,
    InvalidValue,
    DuplicateKey,
    BrokenReference,

    /** An attachment file is neither in the ZIP nor listed as missing, or its name is not allowed. */
    AttachmentFile,
}

/** The first problem found: [where] is a table, a manifest field or a ZIP entry. */
data class BackupProblem(
    val reason: BackupProblemReason,
    val where: String,
    val detail: String? = null,
)

/** What replacing with a backup does, computed before anything is written. */
data class BackupImportPreview(
    val info: BackupInfo,
    /** Name of the active motorcycle if the backup replaces it, or null. */
    val replacedMotorcycle: String?,
    /** The active motorcycle is deleted in the backup: replacing it deletes it. */
    val deletesActiveMotorcycle: Boolean,
    /** Names of the motorcycles added (or brought back after a deletion). */
    val addedMotorcycles: List<String>,
    /** Names of the motorcycles of the backup that are left as they are on the device. */
    val skippedMotorcycles: List<String>,
    /** Records, ride points and settings not counted. */
    val added: Int,
    val updated: Int,
    val deleted: Int,
    /** Keys of the settings with a value that is not allowed: the local one stays. */
    val invalidSettings: List<String>,
)

sealed interface BackupImportOutcome {
    /** The preview: nothing has been written. */
    data class Ready(val preview: BackupImportPreview) : BackupImportOutcome

    /** Written. [missingFiles] are the imported attachments that have no file on the device. */
    data class Done(val preview: BackupImportPreview, val missingFiles: List<String>) : BackupImportOutcome

    /** The file was refused: [reason] is never [BackupInspection.Valid]. */
    data class Rejected(val reason: BackupInspection) : BackupImportOutcome

    /** A ride is being recorded: nothing is imported until it ends. */
    data object RideInProgress : BackupImportOutcome
}

sealed interface BackupInspection {
    data class Valid(val info: BackupInfo) : BackupInspection

    /** Not a ZIP, without manifest or data (for example an interrupted export), or damaged. */
    data object NotABackup : BackupInspection

    /** Written by a newer version of the app. */
    data object NewerVersion : BackupInspection

    data class Invalid(val problem: BackupProblem) : BackupInspection
}
