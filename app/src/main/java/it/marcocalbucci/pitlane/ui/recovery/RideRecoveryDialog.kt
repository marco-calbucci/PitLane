package it.marcocalbucci.pitlane.ui.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.usecase.DiscardOnlyReason
import it.marcocalbucci.pitlane.recovery.RideRecoveryAction
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.rides.DiscardConfirmDialog
import it.marcocalbucci.pitlane.ui.rides.RideSummaryFormat
import java.time.ZoneId

/**
 * Offer for a ride left in `recording` (7l): Save or Delete, or only Delete. There is no "Resume".
 * "Più tardi" ([onLater]) closes the dialog and writes nothing; the Giri tab keeps showing the ride
 * to recover. Saving opens the review (`RideFinishDialog`, drawn by the caller); deleting asks for a
 * confirmation first. [failed] is true after a delete that threw.
 */
@Composable
fun RideRecoveryDialog(
    state: RideRecoveryState,
    failed: Boolean,
    onSave: (rideId: String) -> Unit,
    onDiscard: (rideId: String) -> Unit,
    onLater: () -> Unit,
) {
    val rideId = state.rideId ?: return
    val zone = ZoneId.systemDefault()
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val message = when (state) {
        is RideRecoveryState.SaveOrDiscard -> stringResource(
            R.string.recovery_message_save,
            RideSummaryFormat.date(state.ride.startedAt, zone),
            RideSummaryFormat.time(state.ride.startedAt, zone),
            state.pointCount,
            RideSummaryFormat.time(state.endedAt, zone),
        )
        is RideRecoveryState.DiscardOnly -> {
            val reason = when (state.reason) {
                DiscardOnlyReason.NoPoints -> R.string.recovery_reason_no_points
                DiscardOnlyReason.MotorcycleNotAlive -> R.string.recovery_reason_moto_gone
            }
            stringResource(
                R.string.recovery_message_discard_only,
                RideSummaryFormat.date(state.ride.startedAt, zone),
                RideSummaryFormat.time(state.ride.startedAt, zone),
                stringResource(reason),
            )
        }
        RideRecoveryState.NothingToRecover -> return
    }

    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(R.string.recovery_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
                if (failed) {
                    WarningBanner(message = stringResource(R.string.recovery_failed))
                }
                if (RideRecoveryAction.Save in state.actions) {
                    Button(
                        onClick = { onSave(rideId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.recovery_save))
                    }
                }
                TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ride_discard_action), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.recovery_later))
                }
            }
        },
        confirmButton = {},
    )

    if (confirmDiscard) {
        DiscardConfirmDialog(
            onConfirm = {
                confirmDiscard = false
                onDiscard(rideId)
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}
