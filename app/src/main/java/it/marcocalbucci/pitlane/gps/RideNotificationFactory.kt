package it.marcocalbucci.pitlane.gps

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import it.marcocalbucci.pitlane.MainActivity
import it.marcocalbucci.pitlane.R

/**
 * Builds the ongoing notification of the GPS service. A tap only reopens the app: no buttons. If the
 * user denied the notification permission the service runs all the same; the notification just is
 * not shown in the shade.
 */
class RideNotificationFactory(private val context: Context) {

    fun build(): Notification {
        createChannel()
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_gps)
            .setContentTitle(context.getString(R.string.ride_notification_title))
            .setContentText(context.getString(R.string.ride_notification_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.ride_notification_channel_name))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "ride_recording"
        const val NOTIFICATION_ID = 1001
    }
}
