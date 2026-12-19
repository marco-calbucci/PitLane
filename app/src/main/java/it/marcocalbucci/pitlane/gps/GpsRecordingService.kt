package it.marcocalbucci.pitlane.gps

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import it.marcocalbucci.pitlane.PitlaneApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Foreground service (type `location`) that listens to the GPS while a ride is recorded. It owns
 * nothing about the ride: every fix goes to [RideRecordingController], which decides what to write.
 * It is started and stopped only through [AndroidGpsServiceLauncher]; if the system restarts it
 * after the process died, there is no recording any more and it stops by itself.
 */
class GpsRecordingService : Service() {

    private var locationManager: LocationManager? = null
    private var listener: LocationListener? = null
    private var scope: CoroutineScope? = null
    private val samples = Channel<GpsSample>(Channel.UNLIMITED)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A service started with startForegroundService must call startForeground in any case.
        try {
            ServiceCompat.startForeground(
                this,
                RideNotificationFactory.NOTIFICATION_ID,
                RideNotificationFactory(this).build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (error: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (error: IllegalStateException) {
            // Start not allowed by the system (for example ForegroundServiceStartNotAllowedException).
            stopSelf()
            return START_NOT_STICKY
        }
        val controller = (application as PitlaneApplication).container.rideRecordingController
        if (listener != null) return START_NOT_STICKY // already listening
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!controller.isRecording || !granted) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!startListening()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = serviceScope
        serviceScope.launch {
            // Fixes are handled one at a time, in arrival order; when none arrives for a while the
            // controller is asked to write the points that have waited too long.
            while (isActive) {
                val received = withTimeoutOrNull(FLUSH_TICK_MS) { samples.receiveCatching() }
                when {
                    received == null -> controller.flushIfDue()
                    received.isClosed -> break
                    else -> received.getOrNull()?.let { controller.onLocation(it) }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        listener?.let { locationManager?.removeUpdates(it) }
        listener = null
        samples.close()
        scope?.cancel()
        scope = null
        super.onDestroy()
    }

    private fun startListening(): Boolean {
        val manager = getSystemService(LocationManager::class.java) ?: return false
        val newListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                samples.trySend(location.toSample())
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        return try {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                MIN_TIME_MS,
                MIN_DISTANCE_M,
                newListener,
                Looper.getMainLooper(),
            )
            locationManager = manager
            listener = newListener
            true
        } catch (error: SecurityException) {
            false
        } catch (error: IllegalArgumentException) {
            // No GPS provider on this device.
            false
        }
    }

    private fun Location.toSample() = GpsSample(
        timeMs = time,
        lat = latitude,
        lon = longitude,
        altitudeM = if (hasAltitude()) altitude else null,
        speedMps = if (hasSpeed()) speed.toDouble() else null,
        accuracyM = if (hasAccuracy()) accuracy.toDouble() else null,
    )

    private companion object {
        const val MIN_TIME_MS = 3_000L
        const val MIN_DISTANCE_M = 5f
        const val FLUSH_TICK_MS = 5_000L
    }
}
