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

/** Detail of the maintenance [id] of the active motorcycle (secondary screen, no bottom bar). */
@Serializable data class MaintenanceDetailRoute(val id: String)

/** Detail of the work [id] of the active motorcycle (secondary screen, no bottom bar). */
@Serializable data class WorkDetailRoute(val id: String)

/** Detail of the saved ride [id] of the active motorcycle (secondary screen, no bottom bar), opened from the Giri tab. */
@Serializable data class RideDetailRoute(val id: String)

/** Archived works of the active motorcycle (secondary screen, no bottom bar), opened from the menu of "Lavori". */
@Serializable data object ArchiveRoute

/** Search of the works of the active motorcycle (secondary screen, no bottom bar), opened from the top bar of "Lavori". */
@Serializable data object SearchRoute
