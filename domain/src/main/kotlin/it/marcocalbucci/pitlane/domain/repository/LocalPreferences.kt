package it.marcocalbucci.pitlane.domain.repository

import it.marcocalbucci.pitlane.domain.model.ThemeMode
import kotlinx.coroutines.flow.StateFlow

/**
 * Preferences local to the device: outside the database and the backup.
 * Values are available immediately (no loading state).
 */
interface LocalPreferences {
    val activeMotorcycleId: StateFlow<String?>
    val themeMode: StateFlow<ThemeMode>

    fun setActiveMotorcycleId(id: String?)
    fun setThemeMode(mode: ThemeMode)
}
