package it.marcocalbucci.pitlane.ride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartPermissionsTest {

    @Test
    fun onAndroid13AsksForLocationAndNotifications() {
        val missing = StartPermissions.missing(sdkInt = 33, locationGranted = false, notificationsGranted = false)

        assertEquals(listOf(RidePermission.Location, RidePermission.Notifications), missing)
    }

    @Test
    fun beforeAndroid13NotificationsAreNeverAsked() {
        val missing = StartPermissions.missing(sdkInt = 32, locationGranted = false, notificationsGranted = false)

        assertEquals(listOf(RidePermission.Location), missing)
    }

    @Test
    fun theBoundaryIsApi33() {
        assertTrue(RidePermission.Notifications in StartPermissions.missing(33, true, false))
        assertFalse(RidePermission.Notifications in StartPermissions.missing(32, true, false))
        assertTrue(RidePermission.Notifications in StartPermissions.missing(34, true, false))
    }

    @Test
    fun grantedPermissionsAreNotAskedAgain() {
        assertEquals(emptyList<RidePermission>(), StartPermissions.missing(34, true, true))
        assertEquals(
            listOf(RidePermission.Notifications),
            StartPermissions.missing(34, locationGranted = true, notificationsGranted = false),
        )
        assertEquals(
            listOf(RidePermission.Location),
            StartPermissions.missing(34, locationGranted = false, notificationsGranted = true),
        )
    }

    @Test
    fun aRideCanStartWithTheLocationAloneButNotWithoutIt() {
        assertTrue(StartPermissions.canStart(locationGranted = true))
        assertFalse(StartPermissions.canStart(locationGranted = false))
    }
}
