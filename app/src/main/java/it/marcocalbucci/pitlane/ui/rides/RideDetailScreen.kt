package it.marcocalbucci.pitlane.ui.rides

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.ui.components.EmptyState
import java.time.ZoneId
import java.util.Locale

/**
 * Detail of a saved ride (secondary screen: back arrow, no bottom bar): the summary, the folder, the
 * favorite and the notes (each with its change button) and the deletion. The map of the track (7n)
 * is the first block.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideDetailScreen(
    state: RideDetailUiState,
    map: RideMapUiState,
    onBack: () -> Unit,
    onEditNotes: () -> Unit,
    onChangeFolder: () -> Unit,
    onChangeFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ride_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (state) {
                RideDetailUiState.Loading -> Unit

                RideDetailUiState.NotFound -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        title = stringResource(R.string.ride_detail_not_found_title),
                        message = stringResource(R.string.ride_detail_not_found_message),
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is RideDetailUiState.Content -> DetailContent(
                    state = state,
                    map = map,
                    onEditNotes = onEditNotes,
                    onChangeFolder = onChangeFolder,
                    onChangeFavorite = onChangeFavorite,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun DetailContent(
    state: RideDetailUiState.Content,
    map: RideMapUiState,
    onEditNotes: () -> Unit,
    onChangeFolder: () -> Unit,
    onChangeFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    val ride = state.ride
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RideMap(state = map)
        SummaryRows(ride)
        if (ride.odometerReadingId != null) {
            Text(
                text = stringResource(R.string.ride_detail_reading_added),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        EditableRow(
            label = stringResource(R.string.ride_detail_folder),
            value = state.folderName,
            actionLabel = stringResource(R.string.ride_detail_change),
            onClick = onChangeFolder,
        )
        EditableRow(
            label = stringResource(R.string.ride_detail_favorite),
            value = state.favoriteName ?: stringResource(R.string.ride_detail_favorite_none),
            actionLabel = stringResource(R.string.ride_detail_change),
            onClick = onChangeFavorite,
        )
        EditableRow(
            label = stringResource(R.string.ride_detail_notes),
            value = ride.notes ?: stringResource(R.string.ride_detail_notes_none),
            actionLabel = stringResource(R.string.ride_detail_edit),
            onClick = onEditNotes,
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Button(
            onClick = onDelete,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
            Text(stringResource(R.string.ride_detail_delete))
        }
    }
}

@Composable
private fun SummaryRows(ride: SavedRide) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = remember { Locale.getDefault() }
    val summary = ride.summary
    InfoRow(stringResource(R.string.ride_row_date), RideSummaryFormat.date(ride.startedAt, zone))
    InfoRow(stringResource(R.string.ride_row_start), RideSummaryFormat.time(ride.startedAt, zone))
    InfoRow(stringResource(R.string.ride_row_end), RideSummaryFormat.time(ride.endedAt, zone))
    InfoRow(
        stringResource(R.string.ride_row_distance),
        stringResource(R.string.ride_value_km, RideSummaryFormat.distanceKm(summary.distanceM, locale)),
    )
    InfoRow(stringResource(R.string.ride_row_total_time), RideSummaryFormat.duration(summary.totalS))
    InfoRow(stringResource(R.string.ride_row_moving_time), RideSummaryFormat.duration(summary.movingS))
    InfoRow(
        stringResource(R.string.ride_row_elevation),
        stringResource(R.string.ride_value_m, summary.elevationGainM),
    )
    InfoRow(
        stringResource(R.string.ride_row_max_speed),
        stringResource(R.string.ride_value_kmh, RideSummaryFormat.speedKmh(summary.maxSpeedMps, locale)),
    )
    InfoRow(stringResource(R.string.ride_row_points), summary.pointCount.toString())
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun EditableRow(label: String, value: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = value, style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionLabel) }
    }
}
