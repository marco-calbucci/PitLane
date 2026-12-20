package it.marcocalbucci.pitlane.ui.rides

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ride.RidePermission
import it.marcocalbucci.pitlane.ride.StartPermissions
import it.marcocalbucci.pitlane.ui.components.BigActionButton
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import java.time.ZoneId

/**
 * The Giri tab: start a ride, see the one in progress and stop it (7l), then the saved rides, the flat
 * folders and the favorites (7m, see [savedRidesItems]). The end-of-ride dialog is [RideFinishDialog],
 * drawn by the caller. The recording part is the first item of the list and is unchanged from 7l.
 *
 * Permissions: the precise location is required (asked together with the approximate one, as Android
 * 12+ wants); the notifications are asked on Android 13+ but never block the ride. Whatever the answer,
 * the start is decided by what is actually granted afterwards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RidesScreen(
    motoName: String,
    state: RideSessionUiState,
    finishOpen: Boolean,
    recoveryPending: Boolean,
    onOpenSelector: () -> Unit,
    onOpenRecovery: () -> Unit,
    onUpdateOdometerChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onLocationDenied: () -> Unit,
    onStop: () -> Unit,
    onDismissMessage: () -> Unit,
    saved: SavedRidesUiState?,
    savedActions: SavedRidesActions,
) {
    val context = LocalContext.current
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnLocationDenied by rememberUpdatedState(onLocationDenied)

    fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (StartPermissions.canStart(isGranted(Manifest.permission.ACCESS_FINE_LOCATION))) {
            currentOnStart()
        } else {
            currentOnLocationDenied()
        }
    }

    val requestStart = {
        val missing = StartPermissions.missing(
            sdkInt = Build.VERSION.SDK_INT,
            locationGranted = isGranted(Manifest.permission.ACCESS_FINE_LOCATION),
            notificationsGranted = Build.VERSION.SDK_INT < StartPermissions.NOTIFICATIONS_MIN_SDK ||
                isGranted(Manifest.permission.POST_NOTIFICATIONS),
        )
        if (missing.isEmpty()) {
            currentOnStart()
        } else {
            permissionLauncher.launch(missing.flatMap { it.manifestNames() }.toTypedArray())
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { MotoTitle(name = motoName, onClick = onOpenSelector) })
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "session") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (recoveryPending) {
                WarningBanner(message = stringResource(R.string.ride_recovery_pending), onClick = onOpenRecovery)
            }
            state.message?.let { message ->
                Column {
                    WarningBanner(message = stringResource(message.textRes()))
                    TextButton(onClick = onDismissMessage) { Text(stringResource(R.string.action_close)) }
                }
            }

            val active = state.activeRide
            if (active != null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.gps_recording_desc),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(
                                R.string.ride_started_at,
                                RideSummaryFormat.time(active.startedAt, ZoneId.systemDefault()),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BigActionButton(
                            text = stringResource(R.string.ride_stop),
                            onClick = onStop,
                            icon = Icons.Filled.Stop,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ride_update_odometer),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.ride_update_odometer_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.updateOdometer, onCheckedChange = onUpdateOdometerChange)
                }
                when {
                    state.starting -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    finishOpen -> Unit
                    else -> BigActionButton(
                        text = stringResource(R.string.ride_start),
                        onClick = requestStart,
                        icon = Icons.Filled.PlayArrow,
                    )
                }
            }
                }
            }
            savedRidesItems(saved, savedActions)
        }
    }
}

/** Manifest permissions behind a [RidePermission]. Android 12+ wants the approximate location asked with the precise one. */
private fun RidePermission.manifestNames(): List<String> = when (this) {
    RidePermission.Location ->
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    RidePermission.Notifications -> listOf(Manifest.permission.POST_NOTIFICATIONS)
}

private fun RideStartMessage.textRes(): Int = when (this) {
    RideStartMessage.PermissionDenied -> R.string.ride_msg_permission_denied
    RideStartMessage.BlockedByRecovery -> R.string.ride_msg_blocked_by_recovery
    RideStartMessage.AlreadyRecording -> R.string.ride_msg_already_recording
    RideStartMessage.MotorcycleNotFound -> R.string.ride_msg_moto_not_found
    RideStartMessage.CannotStart -> R.string.ride_msg_cannot_start
    RideStartMessage.Failed -> R.string.ride_msg_failed
}
