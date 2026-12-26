package it.marcocalbucci.pitlane.data

import android.content.Context
import it.marcocalbucci.pitlane.data.backup.BackupReplacer
import it.marcocalbucci.pitlane.data.backup.ZipBackupExporter
import it.marcocalbucci.pitlane.data.db.DatabaseDriverFactory
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.data.media.PhotoProcessor
import it.marcocalbucci.pitlane.data.media.VideoMetadataReader
import it.marcocalbucci.pitlane.data.preferences.SharedPreferencesLocalPreferences
import it.marcocalbucci.pitlane.data.purge.TrashPurger
import it.marcocalbucci.pitlane.data.repository.SqlDelightAttachmentRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightChecklistRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightDisassemblyRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightFavoriteRouteRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightFolderRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightMaintenanceRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightMotorcycleRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightOdometerRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightRideFolderRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightRideRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightWorkRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightWorkSearchRepository
import it.marcocalbucci.pitlane.domain.repository.AttachmentRepository
import it.marcocalbucci.pitlane.domain.repository.BackupExporter
import it.marcocalbucci.pitlane.domain.repository.BackupImporter
import it.marcocalbucci.pitlane.domain.repository.ChecklistRepository
import it.marcocalbucci.pitlane.domain.repository.DisassemblyRepository
import it.marcocalbucci.pitlane.domain.repository.FavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.RideFolderRepository
import it.marcocalbucci.pitlane.domain.repository.RideRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import it.marcocalbucci.pitlane.domain.repository.WorkSearchRepository
import java.io.File

/**
 * Entry point of `:data` for the app layer. It creates the database and the implementations and
 * exposes only the interfaces of `:domain` (plus [attachmentFileStore], [trashPurger],
 * [photoProcessor] and [videoMetadataReader], whose public API has no database type): no SQLDelight
 * type crosses the module boundary, so `:app` does not depend on the database library. The database
 * is opened on first use.
 */
class PitlaneData(context: Context) {
    private val appContext: Context = context.applicationContext

    private val database: PitlaneDatabase by lazy {
        PitlaneDatabase(DatabaseDriverFactory(appContext).create())
    }

    val motorcycleRepository: MotorcycleRepository by lazy { SqlDelightMotorcycleRepository(database) }

    val odometerRepository: OdometerRepository by lazy { SqlDelightOdometerRepository(database) }

    val maintenanceRepository: MaintenanceRepository by lazy { SqlDelightMaintenanceRepository(database) }

    val folderRepository: FolderRepository by lazy { SqlDelightFolderRepository(database) }

    val workRepository: WorkRepository by lazy { SqlDelightWorkRepository(database) }

    val workSearchRepository: WorkSearchRepository by lazy { SqlDelightWorkSearchRepository(database) }

    val checklistRepository: ChecklistRepository by lazy { SqlDelightChecklistRepository(database) }

    val disassemblyRepository: DisassemblyRepository by lazy { SqlDelightDisassemblyRepository(database) }

    val attachmentRepository: AttachmentRepository by lazy { SqlDelightAttachmentRepository(database) }

    val rideRepository: RideRepository by lazy { SqlDelightRideRepository(database) }

    val rideFolderRepository: RideFolderRepository by lazy { SqlDelightRideFolderRepository(database) }

    val favoriteRouteRepository: FavoriteRouteRepository by lazy { SqlDelightFavoriteRouteRepository(database) }

    /** Files of the attachments in `filesDir/attachments`. */
    val attachmentFileStore: AttachmentFileStore by lazy {
        AttachmentFileStore(File(appContext.filesDir, ATTACHMENTS_DIRECTORY))
    }

    /** Manual export of the whole database and of the attachments to a ZIP. */
    val backupExporter: BackupExporter by lazy { ZipBackupExporter(database, attachmentFileStore) }

    /** Import of a backup by replacement. */
    val backupImporter: BackupImporter by lazy { BackupReplacer(database, attachmentFileStore) }

    /** Reduces the picked photos to the stored JPEG, without EXIF data. */
    val photoProcessor: PhotoProcessor by lazy { PhotoProcessor() }

    val videoMetadataReader: VideoMetadataReader by lazy { VideoMetadataReader() }

    /** Physical purge of the records deleted more than 30 days ago, run once at app start. */
    val trashPurger: TrashPurger by lazy { TrashPurger(database, attachmentFileStore) }

    val localPreferences: LocalPreferences by lazy {
        SharedPreferencesLocalPreferences(
            appContext.getSharedPreferences(SharedPreferencesLocalPreferences.FILE_NAME, Context.MODE_PRIVATE),
        )
    }

    private companion object {
        const val ATTACHMENTS_DIRECTORY = "attachments"
    }
}
