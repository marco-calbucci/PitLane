package it.marcocalbucci.pitlane.data.preferences

import android.content.SharedPreferences
import it.marcocalbucci.pitlane.domain.model.ThemeMode
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [LocalPreferences] on Android `SharedPreferences`: active motorcycle and theme, local to the
 * device and outside the database and the backup. Values are read once at creation, so the flows
 * always have a value (no loading state); writes update the flow first and then persist.
 */
class SharedPreferencesLocalPreferences(
    private val preferences: SharedPreferences,
) : LocalPreferences {
    private val active = MutableStateFlow(preferences.getString(KEY_ACTIVE_MOTORCYCLE, null))
    private val theme = MutableStateFlow(readTheme())

    override val activeMotorcycleId: StateFlow<String?> = active.asStateFlow()
    override val themeMode: StateFlow<ThemeMode> = theme.asStateFlow()

    override fun setActiveMotorcycleId(id: String?) {
        active.value = id
        val editor = preferences.edit()
        if (id == null) {
            editor.remove(KEY_ACTIVE_MOTORCYCLE)
        } else {
            editor.putString(KEY_ACTIVE_MOTORCYCLE, id)
        }
        editor.apply()
    }

    override fun setThemeMode(mode: ThemeMode) {
        theme.value = mode
        preferences.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    private fun readTheme(): ThemeMode {
        val stored = preferences.getString(KEY_THEME_MODE, null)
        return ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.System
    }

    companion object {
        /** File name to pass to `Context.getSharedPreferences`. */
        const val FILE_NAME = "pitlane_local_preferences"

        private const val KEY_ACTIVE_MOTORCYCLE = "active_motorcycle_id"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}
