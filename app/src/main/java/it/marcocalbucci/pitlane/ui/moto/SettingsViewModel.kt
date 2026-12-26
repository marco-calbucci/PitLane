package it.marcocalbucci.pitlane.ui.moto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.backup.BackupExportController
import it.marcocalbucci.pitlane.backup.BackupExportState
import it.marcocalbucci.pitlane.domain.model.ThemeMode
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import kotlinx.coroutines.flow.StateFlow

/**
 * Settings screen: the theme (a local preference, outside the database and the backup) and the export
 * of the backup, whose state lives in the application controller and survives this screen.
 */
class SettingsViewModel(
    private val preferences: LocalPreferences,
    private val backupExport: BackupExportController,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode

    val backupState: StateFlow<BackupExportState> = backupExport.state

    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    fun exportBackup(uri: String) {
        backupExport.start(uri)
    }

    fun onBackupPickerUnavailable() {
        backupExport.onPickerUnavailable()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(container.localPreferences, container.backupExportController) }
        }
    }
}
