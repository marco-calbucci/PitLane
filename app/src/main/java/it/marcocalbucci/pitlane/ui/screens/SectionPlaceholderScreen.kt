package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.navigation.TopLevelDestination

/** Placeholder for a main section not built yet: same top bar as the real one, with the moto selector. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionPlaceholderScreen(
    destination: TopLevelDestination,
    motoName: String,
    onOpenSelector: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { MotoTitle(name = motoName, onClick = onOpenSelector) },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            EmptyState(
                title = stringResource(destination.labelRes),
                message = stringResource(R.string.placeholder_coming_soon),
                icon = destination.unselectedIcon,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
