package it.marcocalbucci.pitlane.ui.maintenance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.ReactivationMode
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.counters.currentLocale

/**
 * Reactivation of a suspended periodic maintenance: "Fare subito" or "Dopo l'intervallo", each
 * with the deadlines it would create. [onReactivated] is called once it is written.
 */
@Composable
fun ReactivationSheet(
    viewModel: ReactivationViewModel,
    usesHours: Boolean,
    onDismissRequest: () -> Unit,
    onReactivated: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) onReactivated()
    }
    val locale = currentLocale()

    BottomSheetForm(
        title = stringResource(R.string.reactivation_title),
        onDismissRequest = onDismissRequest,
        actions = {
            TextButton(
                onClick = onDismissRequest,
                enabled = !state.busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        val blocked = state.blocked
        val notComputable = state.notComputable
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            blocked != null -> Text(
                text = stringResource(
                    when (blocked) {
                        ReactivationBlock.NotSuspended -> R.string.reactivation_not_suspended
                        ReactivationBlock.NotFound -> R.string.maintenance_edit_not_found
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )

            else -> Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (notComputable != null) {
                    Text(
                        text = stringResource(R.string.reactivation_not_computable),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (notComputable.isEmpty()) {
                        WarningBanner(message = stringResource(R.string.reactivation_no_repetition))
                    }
                }
                // Why a unit cannot be computed (and is lost, when something else can).
                (notComputable ?: state.skippedUnits).sorted().forEach { unit ->
                    WarningBanner(
                        message = stringResource(
                            skippedText(unit, usesHours, lost = notComputable == null),
                        ),
                    )
                }
                state.options.forEach { option ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(
                                when (option.mode) {
                                    ReactivationMode.Now -> R.string.reactivation_now_title
                                    ReactivationMode.AfterInterval -> R.string.reactivation_after_title
                                },
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { heading() },
                        )
                        option.dues.forEach { due ->
                            Text(text = nextDueText(due, locale), style = MaterialTheme.typography.bodyLarge)
                        }
                        Button(
                            onClick = { viewModel.reactivate(option.mode) },
                            enabled = !state.busy && !state.done,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp),
                        ) {
                            Text(
                                stringResource(
                                    when (option.mode) {
                                        ReactivationMode.Now -> R.string.reactivation_now_action
                                        ReactivationMode.AfterInterval -> R.string.reactivation_after_action
                                    },
                                ),
                            )
                        }
                    }
                }
                if (state.failed) {
                    Text(
                        text = stringResource(R.string.reactivation_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** Dates are always computable, so only km and hours can be skipped. */
private fun skippedText(unit: DueUnit, usesHours: Boolean, lost: Boolean): Int = when {
    unit == DueUnit.Hours && !usesHours ->
        if (lost) R.string.reactivation_lost_hours_unused else R.string.reactivation_why_hours_unused
    unit == DueUnit.Hours ->
        if (lost) R.string.reactivation_lost_hours_missing else R.string.reactivation_why_hours_missing
    else -> if (lost) R.string.reactivation_lost_km_missing else R.string.reactivation_why_km_missing
}
