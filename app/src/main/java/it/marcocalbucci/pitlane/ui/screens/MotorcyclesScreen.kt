package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.ui.moto.MotorcycleListItem

/** Impostazioni → Moto: all the motorcycles; a tap opens the detail, the FAB adds a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotorcyclesScreen(
    motorcycles: List<Motorcycle>,
    activeId: String,
    onOpenMotorcycle: (String) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_motorcycles)) },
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
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.moto_add),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            // Room for the FAB under the last row.
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            items(motorcycles, key = { it.id }) { motorcycle ->
                MotorcycleListItem(
                    motorcycle = motorcycle,
                    isActive = motorcycle.id == activeId,
                    onClick = { onOpenMotorcycle(motorcycle.id) },
                )
            }
        }
    }
}
