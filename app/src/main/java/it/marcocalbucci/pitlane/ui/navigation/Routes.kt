package it.marcocalbucci.pitlane.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe routes (Navigation Compose + kotlinx.serialization).

@Serializable data object HomeRoute
@Serializable data object MaintenanceRoute
@Serializable data object WorksRoute
@Serializable data object RidesRoute
@Serializable data object CountersRoute
@Serializable data object SettingsRoute

/** Impostazioni → Moto: list of all the motorcycles. */
@Serializable data object MotorcyclesRoute

/** Motorcycle form: [id] null = new motorcycle, otherwise detail/edit of that motorcycle. */
@Serializable data class MotorcycleEditRoute(val id: String? = null)

/** Read-only detail of the maintenance [id] of the active motorcycle (secondary screen, no bottom bar). */
@Serializable data class MaintenanceDetailRoute(val id: String)
