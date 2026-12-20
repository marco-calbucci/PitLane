package it.marcocalbucci.pitlane.ui.rides

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.usecase.RideReadingProposal
import it.marcocalbucci.pitlane.domain.usecase.RideReadingSkip
import it.marcocalbucci.pitlane.ride.FinishDiscardOnly
import it.marcocalbucci.pitlane.ride.FinishNotice
import it.marcocalbucci.pitlane.ride.FinishPhase
import it.marcocalbucci.pitlane.ride.RideFinishState
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import java.time.ZoneId
import java.util.Locale

/**
 * The end of a ride (7l), shared by the Giri tab (live end) and the recovery dialog (save at the last
 * point): one dialog for every state of [RideFinishState]. Nothing is written here: each button calls
 * back into the flow. [RideFinishState.Idle] shows nothing.
 */
@Composable
fun RideFinishDialog(
    state: RideFinishState,
    onSave: (addReading: Boolean) -> Unit,
    onDiscard: () -> Unit,
    onRetry: () -> Unit,
    onLeave: () -> Unit,
) {
    when (state) {
        RideFinishState.Idle -> Unit
        is RideFinishState.Working -> WorkingDialog(state.phase)
        is RideFinishState.Review -> ReviewDialog(state, onSave, onDiscard, onLeave)
        is RideFinishState.DiscardOnly -> DiscardOnlyDialog(state, onDiscard, onLeave)
        is RideFinishState.Failed -> FailedDialog(onRetry, onLeave)
        is RideFinishState.Saved -> {
            val distance = RideSummaryFormat.distanceKm(state.ride.summary.distanceM, Locale.getDefault())
            val message = stringResource(R.string.ride_saved_message, distance) +
                if (state.ride.odometerReadingId != null) " " + stringResource(R.string.ride_saved_reading_added) else ""
            ResultDialog(R.string.ride_saved_title, message, onLeave)
        }
        RideFinishState.Discarded ->
            ResultDialog(R.string.ride_discarded_title, stringResource(R.string.ride_discarded_message), onLeave)
        RideFinishState.NothingLeft ->
            ResultDialog(R.string.ride_nothing_left_title, stringResource(R.string.ride_nothing_left_message), onLeave)
    }
}

/** Confirmation before a ride is deleted for good: used by the review and by the recovery dialog. */
@Composable
fun DiscardConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ride_discard_title)) },
        text = { Text(stringResource(R.string.ride_discard_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.ride_discard_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun WorkingDialog(phase: FinishPhase) {
    val message = when (phase) {
        FinishPhase.Stopping -> R.string.ride_working_stopping
        FinishPhase.Preparing -> R.string.ride_working_preparing
        FinishPhase.Saving -> R.string.ride_working_saving
        FinishPhase.Discarding -> R.string.ride_working_discarding
    }
    // No way out while a step runs: the flow ignores further requests anyway.
    AlertDialog(
        onDismissRequest = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(16.dp))
                Text(stringResource(message))
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun ReviewDialog(
    state: RideFinishState.Review,
    onSave: (Boolean) -> Unit,
    onDiscard: () -> Unit,
    onLeave: () -> Unit,
) {
    val summary = state.ready.summary
    val locale = Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val context = LocalContext.current
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onLeave,
        title = { Text(stringResource(R.string.ride_review_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.notice?.let { notice ->
                    val text = when (notice) {
                        FinishNotice.ReadingChanged -> R.string.ride_notice_reading_changed
                        FinishNotice.SituationChanged -> R.string.ride_notice_situation_changed
                    }
                    WarningBanner(message = stringResource(text))
                }
                if (state.lostPoints > 0) {
                    WarningBanner(
                        message = context.resources.getQuantityString(
                            R.plurals.ride_lost_points,
                            state.lostPoints,
                            state.lostPoints,
                        ),
                    )
                }
                SummaryRow(
                    stringResource(R.string.ride_row_date),
                    RideSummaryFormat.date(state.ready.ride.startedAt, zone),
                )
                SummaryRow(
                    stringResource(R.string.ride_row_start),
                    RideSummaryFormat.time(state.ready.ride.startedAt, zone),
                )
                SummaryRow(
                    stringResource(R.string.ride_row_end),
                    RideSummaryFormat.time(state.ready.endedAt, zone),
                )
                SummaryRow(
                    stringResource(R.string.ride_row_distance),
                    stringResource(R.string.value_km, RideSummaryFormat.distanceKm(summary.distanceM, locale)),
                )
                SummaryRow(stringResource(R.string.ride_row_total_time), RideSummaryFormat.duration(summary.totalS))
                SummaryRow(stringResource(R.string.ride_row_moving_time), RideSummaryFormat.duration(summary.movingS))
                SummaryRow(
                    stringResource(R.string.ride_row_elevation),
                    stringResource(R.string.ride_value_m, summary.elevationGainM),
                )
                SummaryRow(
                    stringResource(R.string.ride_row_max_speed),
                    stringResource(R.string.ride_value_kmh, RideSummaryFormat.speedKmh(summary.maxSpeedMps, locale)),
                )
                SummaryRow(stringResource(R.string.ride_row_points), summary.pointCount.toString())

                Spacer(Modifier.height(8.dp))
                when (val proposal = state.ready.proposal) {
                    is RideReadingProposal.Proposed -> {
                        Text(
                            text = stringResource(
                                R.string.ride_proposal_text,
                                OdometerFormat.formatKm(proposal.reading.kmM, locale),
                                OdometerFormat.formatDate(proposal.reading.readingDate),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        DialogButton(R.string.ride_save_with_reading, onClick = { onSave(true) })
                        DialogButton(R.string.ride_save_without_reading, onClick = { onSave(false) }, emphasized = false)
                    }
                    is RideReadingProposal.NotProposed -> {
                        skipMessage(proposal.reason)?.let { message ->
                            Text(
                                text = stringResource(message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DialogButton(R.string.ride_save, onClick = { onSave(false) })
                    }
                }
                TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ride_discard_action), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ride_decide_later))
                }
            }
        },
        confirmButton = {},
    )

    if (confirmDiscard) {
        DiscardConfirmDialog(
            onConfirm = {
                confirmDiscard = false
                onDiscard()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun DiscardOnlyDialog(
    state: RideFinishState.DiscardOnly,
    onDiscard: () -> Unit,
    onLeave: () -> Unit,
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val cause = when (state.cause) {
        FinishDiscardOnly.NoPoints -> R.string.ride_discard_only_no_points
        FinishDiscardOnly.MotorcycleNotAlive -> R.string.ride_discard_only_moto_gone
        FinishDiscardOnly.EndedBeforeStart -> R.string.ride_discard_only_ended_before_start
    }
    AlertDialog(
        onDismissRequest = onLeave,
        title = { Text(stringResource(R.string.ride_discard_only_title)) },
        text = { Text(stringResource(cause)) },
        confirmButton = {
            TextButton(onClick = { confirmDiscard = true }) {
                Text(stringResource(R.string.ride_discard_action), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.ride_decide_later)) }
        },
    )
    if (confirmDiscard) {
        DiscardConfirmDialog(
            onConfirm = {
                confirmDiscard = false
                onDiscard()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun FailedDialog(onRetry: () -> Unit, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLeave,
        title = { Text(stringResource(R.string.ride_failed_title)) },
        text = { Text(stringResource(R.string.ride_failed_message)) },
        confirmButton = {
            TextButton(onClick = onRetry) { Text(stringResource(R.string.ride_retry)) }
        },
        dismissButton = {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@Composable
private fun ResultDialog(@StringRes title: Int, message: String, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLeave,
        title = { Text(stringResource(title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.action_ok)) }
        },
    )
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DialogButton(@StringRes text: Int, onClick: () -> Unit, emphasized: Boolean = true) {
    val modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
    if (emphasized) {
        Button(onClick = onClick, modifier = modifier) { Text(stringResource(text)) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(stringResource(text)) }
    }
}

/** Why no odometer reading is proposed, or null when the user simply left the switch off. */
@StringRes
private fun skipMessage(reason: RideReadingSkip): Int? = when (reason) {
    RideReadingSkip.Disabled -> null
    RideReadingSkip.EmptyHistory -> R.string.ride_skip_no_readings
    RideReadingSkip.FutureDate, RideReadingSkip.DateBeforeLast -> R.string.ride_skip_date
    RideReadingSkip.NoDistance -> R.string.ride_skip_no_distance
    RideReadingSkip.KmOverflow, RideReadingSkip.NotNeeded -> R.string.ride_skip_other
}
