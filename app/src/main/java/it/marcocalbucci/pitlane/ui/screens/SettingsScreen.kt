package it.marcocalbucci.pitlane.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.backup.BackupExportState
import it.marcocalbucci.pitlane.domain.model.ThemeMode
import it.marcocalbucci.pitlane.ui.components.GlassWideButton
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.maintenance.GlassSection
import it.marcocalbucci.pitlane.ui.maintenance.PageHeading
import it.marcocalbucci.pitlane.ui.maintenance.RoundIconButton
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

/**
 * Settings (secondary screen: back button, no bottom bar) in the glass style: motorcycles, theme,
 * backup and app version.
 */
@Composable
fun SettingsScreen(
    appVersionName: String,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenMotorcycles: () -> Unit,
    backupState: BackupExportState,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onBack: () -> Unit,
) {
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
            ) {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    onClick = onBack,
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PageHeading(
                kicker = stringResource(R.string.settings_page_kicker),
                title = stringResource(R.string.title_settings),
                subtitle = stringResource(R.string.settings_page_subtitle),
            )

            GlassSection(
                kicker = stringResource(R.string.settings_garage_kicker),
                title = stringResource(R.string.settings_motorcycles),
            ) {
                MotorcyclesRow(onClick = onOpenMotorcycles)
            }

            GlassSection(
                kicker = stringResource(R.string.settings_section_appearance),
                title = stringResource(R.string.settings_theme),
            ) {
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ThemeOption(R.string.theme_system, ThemeMode.System, themeMode, onThemeModeChange)
                    ThemeOption(R.string.theme_light, ThemeMode.Light, themeMode, onThemeModeChange)
                    ThemeOption(R.string.theme_dark, ThemeMode.Dark, themeMode, onThemeModeChange)
                }
            }

            GlassSection(
                kicker = stringResource(R.string.backup_kicker),
                title = stringResource(R.string.backup_title),
            ) {
                BackupContent(state = backupState, onExport = onExportBackup, onImport = onImportBackup)
            }

            Text(
                text = stringResource(R.string.settings_version, appVersionName).uppercase(),
                style = kickerStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Export and import buttons and outcome of the last export. */
@Composable
private fun BackupContent(state: BackupExportState, onExport: () -> Unit, onImport: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val running = state == BackupExportState.Running
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.backup_hint),
            style = MaterialTheme.typography.bodyMedium,
        )
        GlassWideButton(
            text = stringResource(if (running) R.string.backup_running else R.string.backup_export),
            onClick = onExport,
            enabled = !running,
        )
        GlassWideButton(
            text = stringResource(R.string.backup_import),
            onClick = onImport,
            enabled = !running,
        )
        val outcome = when (state) {
            BackupExportState.Idle, BackupExportState.Running -> null
            is BackupExportState.Succeeded -> if (state.missingAttachments == 0) {
                stringResource(R.string.backup_done)
            } else {
                pluralStringResource(
                    R.plurals.backup_done_missing,
                    state.missingAttachments,
                    state.missingAttachments,
                )
            }
            is BackupExportState.Failed -> stringResource(
                if (state.fileLeftBehind) R.string.backup_failed_file_left else R.string.backup_failed,
            )
            BackupExportState.PickerUnavailable -> stringResource(R.string.backup_picker_unavailable)
        }
        if (outcome != null) {
            Text(
                text = outcome,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state is BackupExportState.Succeeded) colors.onSurface else colors.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** Opens the list of the motorcycles. */
@Composable
private fun MotorcyclesRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 64.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_motorcycles_hint),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One theme: the chosen one has a raised background and a check mark (never color alone). */
@Composable
private fun ThemeOption(
    @StringRes labelRes: Int,
    option: ThemeMode,
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isSelected = option == selected
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) colors.surfaceContainerLowest else Color.Transparent)
            .selectable(
                selected = isSelected,
                onClick = { onSelect(option) },
                role = Role.RadioButton,
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            ),
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
