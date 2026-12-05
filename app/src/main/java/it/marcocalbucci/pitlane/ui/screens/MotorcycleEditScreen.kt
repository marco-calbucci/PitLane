package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.moto.MotoFormFields
import it.marcocalbucci.pitlane.ui.moto.MotoFormViewModel

/** How long the delete button must be held down: a deliberate confirmation. */
private const val DELETE_HOLD_MILLIS = 5_000

/**
 * "Nuova moto" ([isEdit] false) or the detail of an existing one ([isEdit] true, with ⋮ → Elimina moto).
 * [onClose] closes the screen; [onDelete] is called only after the held-down confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotorcycleEditScreen(
    viewModel: MotoFormViewModel,
    isEdit: Boolean,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.saved) {
        if (state.saved) {
            onClose()
            viewModel.consumeSaved()
        }
    }
    LaunchedEffect(state.notFound) {
        if (state.notFound) onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (isEdit) R.string.title_motorcycle_detail else R.string.title_new_motorcycle,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    if (isEdit) {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.moto_delete)) },
                                onClick = {
                                    menuOpen = false
                                    confirmingDelete = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MotoFormFields(
                    state = state,
                    onNameChange = viewModel::onNameChange,
                    onBrandChange = viewModel::onBrandChange,
                    onModelChange = viewModel::onModelChange,
                    onYearChange = viewModel::onYearChange,
                    onPlateChange = viewModel::onPlateChange,
                    onUsesHoursChange = viewModel::onUsesHoursChange,
                )
                // Right under the "uses hours" switch (the last field); it does not block saving.
                val hoursOffCount = state.hoursOffWarningCount
                if (hoursOffCount > 0) {
                    WarningBanner(
                        message = pluralStringResource(R.plurals.moto_hours_off_warning, hoursOffCount, hoursOffCount),
                    )
                }
                if (state.failed) {
                    Text(
                        text = stringResource(R.string.moto_save_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Text(stringResource(R.string.moto_save))
                }
            }
        }
    }

    if (confirmingDelete) {
        ConfirmSheet(
            title = stringResource(R.string.moto_delete_title, state.loadedName),
            message = stringResource(R.string.moto_delete_message),
            confirmLabel = stringResource(R.string.moto_delete_confirm),
            onConfirm = {
                confirmingDelete = false
                onDelete()
            },
            onDismissRequest = { confirmingDelete = false },
            destructive = true,
            holdToConfirmMillis = DELETE_HOLD_MILLIS,
        )
    }
}
