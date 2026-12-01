package it.marcocalbucci.pitlane.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe routes (Navigation Compose + kotlinx.serialization).

@Serializable data object HomeRoute
@Serializable data object MaintenanceRoute
@Serializable data object WorksRoute
@Serializable data object RidesRoute
@Serializable data object CountersRoute
@Serializable data object SettingsRoute
