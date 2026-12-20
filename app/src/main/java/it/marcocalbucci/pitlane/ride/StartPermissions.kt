package it.marcocalbucci.pitlane.ride

/** The runtime permissions a GPS ride cares about (7l). The UI maps them to the manifest strings. */
enum class RidePermission {
    /** Precise location: without it the foreground service of type `location` cannot start. */
    Location,

    /** Notifications (Android 13+): without it the ride is still recorded, but its notification is hidden. */
    Notifications,
}

/**
 * Which permissions to ask for before starting a ride, and whether the ride can start. Pure Kotlin:
 * the Android version and the granted permissions come in as plain values, so the rules are tested
 * on the JVM.
 *
 * Location is required. Notifications are asked for on Android 13 (API 33) and later, but a refusal
 * does not block the ride: the foreground service runs anyway.
 */
object StartPermissions {
    /** First Android version with the `POST_NOTIFICATIONS` runtime permission (Tiramisu). */
    const val NOTIFICATIONS_MIN_SDK = 33

    /** The permissions still to ask for, location first. Empty when nothing is missing. */
    fun missing(
        sdkInt: Int,
        locationGranted: Boolean,
        notificationsGranted: Boolean,
    ): List<RidePermission> = buildList {
        if (!locationGranted) add(RidePermission.Location)
        if (sdkInt >= NOTIFICATIONS_MIN_SDK && !notificationsGranted) add(RidePermission.Notifications)
    }

    /** A ride can start as soon as the precise location is granted. */
    fun canStart(locationGranted: Boolean): Boolean = locationGranted
}
