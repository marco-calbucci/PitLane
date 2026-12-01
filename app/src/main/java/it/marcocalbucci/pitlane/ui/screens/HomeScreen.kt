package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import it.marcocalbucci.pitlane.ui.components.BadgeStatus
import it.marcocalbucci.pitlane.ui.components.BigActionButton
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import it.marcocalbucci.pitlane.ui.components.WarningBanner

/**
 * Home placeholder (Step 2): real top bar and quick actions, plus a quick preview
 * of the shared components to check how they render in light and dark theme.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // Moto selector arrives with Step 4.
                    MotoTitle(name = stringResource(R.string.placeholder_moto_name), onClick = {})
                },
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.preview_counter_value),
                style = MaterialTheme.typography.displaySmall,
            )
            WarningBanner(message = stringResource(R.string.preview_warning_stale), onClick = {})

            HorizontalDivider()
            Text(
                text = stringResource(R.string.preview_components_title),
                style = MaterialTheme.typography.titleMedium,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BadgeStatus.entries.forEach { StatusBadge(status = it) }
            }
            EmptyState(title = stringResource(R.string.empty_all_good))

            Spacer(Modifier.height(8.dp))
            BigActionButton(
                text = stringResource(R.string.action_update_counters),
                onClick = {},
                icon = Icons.Filled.Speed,
                emphasized = false,
            )
            BigActionButton(
                text = stringResource(R.string.action_start_ride),
                onClick = {},
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
