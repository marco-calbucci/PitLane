package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import java.time.Instant
import java.time.LocalDate

// Shared builders of the JVM tests of the ride screens (7m): fixed dates, no clock, no Android.

internal val BASE_INSTANT: Instant = Instant.parse("2026-12-01T08:00:00Z")

internal fun testSummary(
    distanceM: Long = 12_000,
    totalS: Long = 1_800,
    movingS: Long = 1_500,
): RideSummary = RideSummary(
    distanceM = distanceM,
    totalS = totalS,
    movingS = movingS,
    elevationGainM = 100,
    pointCount = 50,
    maxSpeedMps = 20.0,
)

internal fun testRide(
    id: String,
    startedAt: Instant = BASE_INSTANT,
    motorcycleId: String = "moto-1",
    rideFolderId: String = "f-sys",
    favoriteRouteId: String? = null,
    odometerReadingId: String? = null,
    notes: String? = null,
): SavedRide = SavedRide(
    id = id,
    motorcycleId = motorcycleId,
    rideFolderId = rideFolderId,
    favoriteRouteId = favoriteRouteId,
    startedAt = startedAt,
    rideDate = LocalDate.of(2026, 12, 1),
    updateOdometer = odometerReadingId != null,
    createdAt = startedAt,
    endedAt = startedAt.plusSeconds(1_800),
    summary = testSummary(),
    odometerReadingId = odometerReadingId,
    notes = notes,
)

internal fun testFolder(
    id: String,
    name: String,
    isSystem: Boolean = false,
    motorcycleId: String = "moto-1",
): RideFolder = RideFolder(
    id = id,
    motorcycleId = motorcycleId,
    name = name,
    isSystem = isSystem,
    createdAt = BASE_INSTANT,
)

internal fun testFavorite(id: String, name: String): FavoriteRoute =
    FavoriteRoute(id = id, name = name, createdAt = BASE_INSTANT)
