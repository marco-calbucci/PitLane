package it.marcocalbucci.pitlane.ui.moto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.domain.model.ThemeMode
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import kotlinx.coroutines.flow.StateFlow

/** Settings screen: for now only the theme, a local preference (outside the database and the backup). */
class SettingsViewModel(
    private val preferences: LocalPreferences,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode

    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(container.localPreferences) }
        }
    }
}
