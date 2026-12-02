package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.usecase.OdometerOverview
import it.marcocalbucci.pitlane.ui.components.BigActionButton
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.counters.CurrentCounters
import it.marcocalbucci.pitlane.ui.moto.motorcycleSummary
import java.time.LocalDate

/**
 * Home (Step 4d): top bar with the moto selector and Settings, the summary of the active motorcycle,
 * its current km (and hours, if it uses them) with the "old data" warning, and the shortcut that
 * opens the new-reading panel in the thumb zone. [overview] is null until the first value arrives.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    motorcycle: Motorcycle,
    overview: OdometerOverview?,
    today: LocalDate,
    onOpenSelector: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateCounters: () -> Unit,
) {
    val summary = motorcycleSummary(motorcycle)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { MotoTitle(name = motorcycle.name, onClick = onOpenSelector) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = motorcycle.name,
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (summary != null) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (overview != null) {
                    CurrentCounters(
                        overview = overview,
                        usesHours = motorcycle.usesHours,
                        today = today,
                        onStaleClick = onUpdateCounters,
                    )
                }
            }
            BigActionButton(
                text = stringResource(R.string.counters_update_action),
                onClick = onUpdateCounters,
                icon = Icons.Filled.Speed,
            )
        }
    }
}
