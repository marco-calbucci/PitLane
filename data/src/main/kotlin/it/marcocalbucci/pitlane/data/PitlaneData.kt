package it.marcocalbucci.pitlane.data

import android.content.Context
import it.marcocalbucci.pitlane.data.db.DatabaseDriverFactory
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.data.files.AttachmentFileStore
import it.marcocalbucci.pitlane.data.preferences.SharedPreferencesLocalPreferences
import it.marcocalbucci.pitlane.data.repository.SqlDelightAttachmentRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightChecklistRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightDisassemblyRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightFolderRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightMaintenanceRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightMotorcycleRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightOdometerRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightWorkRepository
import it.marcocalbucci.pitlane.domain.repository.AttachmentRepository
import it.marcocalbucci.pitlane.domain.repository.ChecklistRepository
import it.marcocalbucci.pitlane.domain.repository.DisassemblyRepository
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository
import java.io.File

/**
 * Entry point of `:data` for the app layer. It creates the database and the implementations and
 * exposes only the interfaces of `:domain` (plus [attachmentFileStore], which has no database type):
 * no SQLDelight type crosses the module boundary, so `:app` does not depend on the database
 * library. The database is opened on first use.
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

    val checklistRepository: ChecklistRepository by lazy { SqlDelightChecklistRepository(database) }

    val disassemblyRepository: DisassemblyRepository by lazy { SqlDelightDisassemblyRepository(database) }

    val attachmentRepository: AttachmentRepository by lazy { SqlDelightAttachmentRepository(database) }

    /** Files of the attachments in `filesDir/attachments`. */
    val attachmentFileStore: AttachmentFileStore by lazy {
        AttachmentFileStore(File(appContext.filesDir, ATTACHMENTS_DIRECTORY))
    }

    val localPreferences: LocalPreferences by lazy {
        SharedPreferencesLocalPreferences(
            appContext.getSharedPreferences(SharedPreferencesLocalPreferences.FILE_NAME, Context.MODE_PRIVATE),
        )
    }

    private companion object {
        const val ATTACHMENTS_DIRECTORY = "attachments"
    }
}
