package it.marcocalbucci.pitlane.gps

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Starts and stops [GpsRecordingService]. It refuses to start the service without the precise
 * location permission: a foreground service of type `location` cannot start without it.
 */
class AndroidGpsServiceLauncher(context: Context) : GpsServiceLauncher {

    private val appContext: Context = context.applicationContext

    override fun start(): Boolean {
        val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return false
        return try {
            ContextCompat.startForegroundService(appContext, Intent(appContext, GpsRecordingService::class.java))
            true
        } catch (error: SecurityException) {
            false
        } catch (error: IllegalStateException) {
            // The system does not allow the start (app not in the foreground).
            false
        }
    }

    override fun stop() {
        appContext.stopService(Intent(appContext, GpsRecordingService::class.java))
    }
}
