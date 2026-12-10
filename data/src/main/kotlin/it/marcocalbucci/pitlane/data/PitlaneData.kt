package it.marcocalbucci.pitlane.data

import android.content.Context
import it.marcocalbucci.pitlane.data.db.DatabaseDriverFactory
import it.marcocalbucci.pitlane.data.db.PitlaneDatabase
import it.marcocalbucci.pitlane.data.preferences.SharedPreferencesLocalPreferences
import it.marcocalbucci.pitlane.data.repository.SqlDelightFolderRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightMaintenanceRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightMotorcycleRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightOdometerRepository
import it.marcocalbucci.pitlane.data.repository.SqlDelightWorkRepository
import it.marcocalbucci.pitlane.domain.repository.FolderRepository
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.repository.WorkRepository

/**
 * Entry point of `:data` for the app layer. It creates the database and the implementations and
 * exposes only the interfaces of `:domain`: no SQLDelight type crosses the module boundary, so `:app`
 * does not depend on the database library. The database is opened on first use.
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

    val localPreferences: LocalPreferences by lazy {
        SharedPreferencesLocalPreferences(
            appContext.getSharedPreferences(SharedPreferencesLocalPreferences.FILE_NAME, Context.MODE_PRIVATE),
        )
    }
}
