package it.marcocalbucci.pitlane.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.WarningBanner
import it.marcocalbucci.pitlane.ui.maintenance.PageHeading
import it.marcocalbucci.pitlane.ui.maintenance.PrimaryActionButton
import it.marcocalbucci.pitlane.ui.maintenance.RoundIconButton
import it.marcocalbucci.pitlane.ui.moto.MotoFormFields
import it.marcocalbucci.pitlane.ui.moto.MotoFormViewModel
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

/** How long the delete button must be held down: a deliberate confirmation. */
private const val DELETE_HOLD_MILLIS = 5_000

/**
 * "Nuova moto" ([isEdit] false) or the detail of an existing one ([isEdit] true, with ⋮ → Elimina moto),
 * in the glass style. [onClose] closes the screen; [onDelete] is called only after the held-down
 * confirmation.
 */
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
        modifier = Modifier.pitlaneBackground(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    onClick = onClose,
                )
                if (isEdit) {
                    // The box anchors the menu under its button.
                    Box {
                        RoundIconButton(
                            icon = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            onClick = { menuOpen = true },
                        )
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
                }
            }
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
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PageHeading(
                    kicker = stringResource(R.string.settings_garage_kicker),
                    title = stringResource(
                        if (isEdit) R.string.title_motorcycle_detail else R.string.title_new_motorcycle,
                    ),
                    // The saved name: it does not change while typing.
                    subtitle = state.loadedName.takeIf { isEdit && it.isNotEmpty() },
                )
                GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                    MotoFormFields(
                        state = state,
                        onNameChange = viewModel::onNameChange,
                        onBrandChange = viewModel::onBrandChange,
                        onModelChange = viewModel::onModelChange,
                        onYearChange = viewModel::onYearChange,
                        onPlateChange = viewModel::onPlateChange,
                        onUsesHoursChange = viewModel::onUsesHoursChange,
                        modifier = Modifier.padding(16.dp),
                    )
                }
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
                // save() ignores a second tap while it is already saving.
                PrimaryActionButton(
                    text = stringResource(R.string.moto_save),
                    onClick = viewModel::save,
                    icon = Icons.Filled.Check,
                )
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
