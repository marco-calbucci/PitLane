package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.attachments.ThumbnailLoader
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.counters.OdometerFormat
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.maintenance.PageHeading
import it.marcocalbucci.pitlane.ui.maintenance.RoundIconButton
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

/** Font scale above which the two sources stack instead of sitting side by side. */
private const val STACK_FONT_SCALE = 1.3f

/**
 * Attachments of one work (not those of its steps): folder and hours, the two sources, the imports
 * and the grid of the thumbnails. The panels are drawn by [AttachmentPanels].
 */
@Composable
fun WorkAttachmentsScreen(
    motorcycleName: String,
    work: WorkDetailState.Loaded,
    usesHours: Boolean,
    viewModel: WorkAttachmentsViewModel,
    thumbnails: ThumbnailLoader,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val enabled = !work.deletion.isBusy
    val canAdd = enabled && !state.preparing
    val entry = work.detail.entry.work
    val path = (listOf(stringResource(R.string.works_root)) + work.detail.path.map { it.name })
        .joinToString(" › ")
    val locale = currentLocale()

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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    onClick = onBack,
                )
                Text(
                    text = stringResource(R.string.work_attachments_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
        },
        bottomBar = {
            WorkActionBar(text = stringResource(R.string.work_ui_back_to_work), onClick = onBack)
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
                kicker = stringResource(R.string.work_ui_attachments_kicker, motorcycleName),
                title = stringResource(R.string.work_attachments_title),
                subtitle = stringResource(R.string.work_ui_attachments_subtitle, entry.title),
            )

            GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    WorkField(
                        label = stringResource(R.string.work_detail_folder),
                        value = path,
                        modifier = Modifier.weight(1f),
                    )
                    val hours = entry.hoursS
                    if (usesHours && hours != null) {
                        WorkField(
                            label = stringResource(R.string.work_detail_hours),
                            value = stringResource(R.string.value_hours, OdometerFormat.formatHours(hours, locale)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            WorksSection(
                kicker = stringResource(R.string.work_ui_add_kicker),
                title = stringResource(R.string.work_ui_add_title),
            ) {
                val camera: @Composable (Modifier) -> Unit = { modifier ->
                    SourceTile(
                        text = stringResource(R.string.work_attachments_take_photo),
                        icon = Icons.Filled.PhotoCamera,
                        enabled = canAdd,
                        onClick = onTakePhoto,
                        modifier = modifier,
                    )
                }
                val gallery: @Composable (Modifier) -> Unit = { modifier ->
                    SourceTile(
                        text = stringResource(R.string.work_attachments_pick),
                        icon = Icons.Filled.PhotoLibrary,
                        enabled = canAdd,
                        onClick = onPickFromGallery,
                        modifier = modifier,
                    )
                }
                if (LocalDensity.current.fontScale > STACK_FONT_SCALE) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        camera(Modifier.fillMaxWidth())
                        gallery(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        camera(Modifier.weight(1f))
                        gallery(Modifier.weight(1f))
                    }
                }
                state.error?.let { AttachmentsMessage(stringResource(errorRes(it)), isError = true) }
            }

            WorksSection(
                kicker = stringResource(R.string.work_ui_archive_kicker),
                title = stringResource(R.string.work_ui_files_title),
                count = if (state.tiles.isEmpty()) {
                    null
                } else {
                    pluralStringResource(R.plurals.work_ui_file_count, state.tiles.size, state.tiles.size)
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.loadFailed) {
                        AttachmentsMessage(stringResource(R.string.work_attachments_load_failed), isError = true)
                    }
                    state.imports.forEach { row ->
                        key(row.jobId) {
                            ImportRowView(row = row, onDismiss = { viewModel.dismissImport(row.jobId) })
                        }
                    }
                    if (state.isEmpty) {
                        AttachmentsMessage(stringResource(R.string.work_attachments_empty), isError = false)
                    }
                    AttachmentGrid(
                        tiles = state.tiles,
                        thumbnails = thumbnails,
                        enabled = enabled,
                        onOpen = viewModel::openAttachment,
                        onDelete = { viewModel.askDelete(it.id) },
                        columns = 2,
                        captioned = true,
                    )
                }
            }
        }
    }
}

/** One source of attachments: a tall glass tile with the icon over the text. */
@Composable
private fun SourceTile(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.alpha(if (enabled) 1f else 0.38f),
        shape = RoundedCornerShape(16.dp),
        // A disabled tile is not clickable at all.
        onClick = onClick.takeIf { enabled },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AttachmentsMessage(text: String, isError: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
    )
}
