package it.marcocalbucci.pitlane.ui.rides

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ride.RidePermission
import it.marcocalbucci.pitlane.ride.StartPermissions
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.GlassSwitch
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.components.staggeredEntrance
import it.marcocalbucci.pitlane.ui.maintenance.AddFab
import it.marcocalbucci.pitlane.ui.maintenance.PageHeading
import it.marcocalbucci.pitlane.ui.maintenance.PrimaryActionButton
import it.marcocalbucci.pitlane.ui.maintenance.VehicleRow
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * The Giri tab in the glass style: active motorcycle and heading, the recording card (start a ride,
 * see the one in progress and stop it, 7l), then the saved rides, the flat folders and the favorites
 * (7m, see [savedRidesItems]). In the list of the folders "+" creates one. The end-of-ride dialog is
 * [RideFinishDialog], drawn by the caller.
 *
 * Permissions: the precise location is required (asked together with the approximate one, as Android
 * 12+ wants); the notifications are asked on Android 13+ but never block the ride. Whatever the answer,
 * the start is decided by what is actually granted afterwards.
 */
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

    val requestStart: () -> Unit = {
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

    // Saved with the navigation state: the entrance is not replayed when the user returns here.
    val entered = rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered.value) {
            delay(900)
            entered.value = true
        }
    }
    val canAddFolder = saved != null &&
        saved.selection.section == RidesSection.Folders &&
        saved.openFolder == null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pitlaneBackground(),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            // The bottom space keeps the last row clear of the floating button.
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (canAddFolder) 88.dp else 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    VehicleRow(name = motoName, onClick = onOpenSelector)
                    PageHeading(
                        kicker = stringResource(R.string.rides_page_kicker),
                        title = stringResource(R.string.nav_rides),
                        subtitle = stringResource(R.string.rides_page_subtitle),
                    )
                }
            }
            item(key = "session") {
                Column(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 16.dp)
                        .staggeredEntrance(0, entered.value),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (recoveryPending) {
                        WarningBanner(
                            message = stringResource(R.string.ride_recovery_pending),
                            onClick = onOpenRecovery,
                        )
                    }
                    state.message?.let { message ->
                        Column {
                            WarningBanner(message = stringResource(message.textRes()))
                            TextButton(onClick = onDismissMessage, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.action_close))
                            }
                        }
                    }

                    val active = state.activeRide
                    if (active != null) {
                        RecordingCard(
                            startedAt = RideSummaryFormat.time(active.startedAt, ZoneId.systemDefault()),
                            onStop = onStop,
                        )
                    } else {
                        StartCard(
                            updateOdometer = state.updateOdometer,
                            starting = state.starting,
                            finishOpen = finishOpen,
                            onUpdateOdometerChange = onUpdateOdometerChange,
                            onStart = requestStart,
                        )
                    }
                }
            }
            savedRidesItems(saved, savedActions)
        }
        if (canAddFolder) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                AddFab(onClick = savedActions.onNewFolder, label = stringResource(R.string.rides_folder_new))
            }
        }
    }
}

/** Dark card of the ride in progress, with the button that stops it. */
@Composable
private fun RecordingCard(startedAt: String, onStop: () -> Unit) {
    val glass = PitlaneTheme.glass
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(glass.night)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.rides_session_kicker).uppercase(),
                style = kickerStyle(),
                color = glass.onNightMuted,
            )
            Text(
                text = stringResource(R.string.gps_recording_desc),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = glass.onNight,
            )
            Text(
                text = stringResource(R.string.ride_started_at, startedAt),
                style = MaterialTheme.typography.bodyMedium,
                color = glass.onNightMuted,
            )
        }
        PrimaryActionButton(
            text = stringResource(R.string.ride_stop),
            onClick = onStop,
            icon = Icons.Filled.Stop,
        )
    }
}

/** The odometer switch and "Inizia giro". */
@Composable
private fun StartCard(
    updateOdometer: Boolean,
    starting: Boolean,
    finishOpen: Boolean,
    onUpdateOdometerChange: (Boolean) -> Unit,
    onStart: () -> Unit,
) {
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .toggleable(
                        value = updateOdometer,
                        role = Role.Switch,
                        onValueChange = onUpdateOdometerChange,
                    )
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ride_update_odometer),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = stringResource(R.string.ride_update_odometer_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                GlassSwitch(checked = updateOdometer)
            }
            when {
                starting -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                finishOpen -> Unit
                else -> PrimaryActionButton(
                    text = stringResource(R.string.ride_start),
                    onClick = onStart,
                    icon = Icons.Filled.PlayArrow,
                )
            }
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
