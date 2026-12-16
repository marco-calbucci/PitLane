package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.attachments.AttachmentFormat
import it.marcocalbucci.pitlane.attachments.FullPhotoLoader
import it.marcocalbucci.pitlane.attachments.ImportFailure
import it.marcocalbucci.pitlane.attachments.Thumbnail
import it.marcocalbucci.pitlane.attachments.ThumbnailLoader
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.ui.attachments.PhotoViewerDialog
import it.marcocalbucci.pitlane.ui.components.ConfirmSheet

private const val COLUMNS = 3

/** Wanted short side of a thumbnail: a third of a phone screen. */
private val THUMBNAIL_SIZE = 128.dp

/**
 * The "Allegati" section of the work detail: the two sources, the imports and the grid of the
 * thumbnails. It also holds the panels of every attachment, those of the steps included. With
 * [enabled] false nothing can be touched.
 */
@Composable
fun AttachmentsBlock(
    viewModel: WorkAttachmentsViewModel,
    thumbnails: ThumbnailLoader,
    photos: FullPhotoLoader,
    enabled: Boolean,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.work_attachments_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )

        SourceButton(
            text = stringResource(R.string.work_attachments_take_photo),
            icon = Icons.Filled.PhotoCamera,
            enabled = enabled && !state.preparing,
            onClick = onTakePhoto,
        )
        SourceButton(
            text = stringResource(R.string.work_attachments_pick),
            icon = Icons.Filled.PhotoLibrary,
            enabled = enabled && !state.preparing,
            onClick = onPickFromGallery,
        )

        state.error?.let { ErrorText(stringResource(errorRes(it))) }
        if (state.loadFailed) ErrorText(stringResource(R.string.work_attachments_load_failed))

        state.imports.forEach { row ->
            key(row.jobId) {
                ImportRowView(row = row, onDismiss = { viewModel.dismissImport(row.jobId) })
            }
        }

        if (state.isEmpty) {
            Text(
                text = stringResource(R.string.work_attachments_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AttachmentGrid(
            tiles = state.tiles,
            thumbnails = thumbnails,
            enabled = enabled,
            onOpen = viewModel::openAttachment,
            onDelete = { viewModel.askDelete(it.id) },
        )
    }

    state.openedPhoto?.let { photo ->
        PhotoViewerDialog(
            title = stringResource(R.string.work_attachments_photo, photo.number),
            fileName = photo.fileName,
            loader = photos,
            onClose = viewModel::closePhoto,
        )
    }

    state.largeVideo?.let { video ->
        ConfirmSheet(
            title = stringResource(R.string.work_attachments_large_video_title),
            message = stringResource(
                R.string.work_attachments_large_video_message,
                AttachmentFormat.sizeMiB(video.sizeBytes),
            ),
            confirmLabel = stringResource(R.string.work_attachments_large_video_confirm),
            onConfirm = viewModel::confirmLargeVideo,
            onDismissRequest = viewModel::dismissLargeVideo,
        )
    }

    state.deleteTarget?.let { tile ->
        ConfirmSheet(
            title = stringResource(R.string.work_attachments_delete_title),
            message = stringResource(
                when (tile.kind) {
                    AttachmentKind.Photo -> R.string.work_attachments_delete_message_photo
                    AttachmentKind.Video -> R.string.work_attachments_delete_message_video
                },
                tile.number,
            ),
            confirmLabel = stringResource(R.string.work_attachments_delete_confirm),
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
            destructive = true,
        )
    }
}

@Composable
private fun SourceButton(text: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text(text)
    }
}

/** The thumbnails in plain rows: a lazy grid cannot live inside the vertical scroll of the detail. */
@Composable
internal fun AttachmentGrid(
    tiles: List<AttachmentTile>,
    thumbnails: ThumbnailLoader,
    enabled: Boolean,
    onOpen: (AttachmentTile) -> Unit,
    onDelete: (AttachmentTile) -> Unit,
) {
    tiles.chunked(COLUMNS).forEach { rowTiles ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rowTiles.forEach { tile ->
                key(tile.id) {
                    TileView(
                        tile = tile,
                        thumbnails = thumbnails,
                        enabled = enabled,
                        onOpen = { onOpen(tile) },
                        onDelete = { onDelete(tile) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            repeat(COLUMNS - rowTiles.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A running import, or a failed one with the button that closes it. */
@Composable
internal fun ImportRowView(row: ImportRow, onDismiss: () -> Unit) {
    val failure = row.failure
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (failure == null) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            Text(
                text = stringResource(
                    when (row.kind) {
                        AttachmentKind.Photo -> R.string.work_attachments_importing_photo
                        AttachmentKind.Video -> R.string.work_attachments_importing_video
                        null -> R.string.work_attachments_importing
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text(
                text = stringResource(
                    when (row.kind) {
                        AttachmentKind.Photo -> R.string.work_attachments_failed_photo
                        AttachmentKind.Video -> R.string.work_attachments_failed_video
                        null -> R.string.work_attachments_failed
                    },
                    stringResource(failureRes(failure, row.ofStep)),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.work_attachments_dismiss_error),
                )
            }
        }
    }
}

/** A square thumbnail that opens its attachment, with its menu. */
@Composable
private fun TileView(
    tile: AttachmentTile,
    thumbnails: ThumbnailLoader,
    enabled: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val sizePx = with(LocalDensity.current) { THUMBNAIL_SIZE.roundToPx() }
    val thumbnail by produceState<Thumbnail?>(initialValue = null, tile.fileName, sizePx) {
        value = thumbnails.load(tile.fileName, tile.kind, sizePx)
    }
    val description = stringResource(
        when (tile.kind) {
            AttachmentKind.Photo -> R.string.work_attachments_photo
            AttachmentKind.Video -> R.string.work_attachments_video
        },
        tile.number,
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(
                enabled = enabled,
                onClickLabel = stringResource(R.string.work_attachments_open),
                role = Role.Button,
                onClick = onOpen,
            ),
    ) {
        when (val current = thumbnail) {
            null -> Unit
            is Thumbnail.Ready -> Image(
                bitmap = current.bitmap.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Thumbnail.Missing -> Placeholder(description, stringResource(R.string.work_attachments_missing))
            Thumbnail.Unreadable -> Placeholder(description, stringResource(R.string.work_attachments_unreadable))
        }

        if (tile.kind == AttachmentKind.Video) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                tile.durationS?.let {
                    Text(text = AttachmentFormat.duration(it), style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // The box keeps the menu anchored to its button.
        Box(modifier = Modifier.align(Alignment.TopEnd)) {
            IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.work_attachments_options, tile.number),
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.work_attachments_delete)) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/** In place of the picture; the screen reader hears which attachment it is and what is wrong. */
@Composable
private fun Placeholder(description: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.BrokenImage,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

internal fun errorRes(error: AttachmentsError): Int = when (error) {
    AttachmentsError.CameraUnavailable -> R.string.work_attachments_no_camera
    AttachmentsError.PrepareFailed -> R.string.work_attachments_prepare_failed
    AttachmentsError.DeleteFailed -> R.string.work_attachments_delete_failed
    AttachmentsError.GalleryUnavailable -> R.string.work_attachments_no_gallery
    AttachmentsError.VideoMissing -> R.string.work_attachments_video_missing
    AttachmentsError.NoVideoPlayer -> R.string.work_attachments_no_video_player
    AttachmentsError.VideoOpenFailed -> R.string.work_attachments_video_open_failed
}

private fun failureRes(failure: ImportFailure, ofStep: Boolean): Int = when (failure) {
    ImportFailure.UnknownFormat -> R.string.attachment_import_unknown_format
    ImportFailure.Unreadable -> R.string.attachment_import_unreadable
    ImportFailure.OwnerNotFound -> if (ofStep) {
        R.string.attachment_import_step_not_found
    } else {
        R.string.attachment_import_owner_not_found
    }
    ImportFailure.InvalidData -> R.string.attachment_import_invalid_data
    ImportFailure.Rejected -> R.string.attachment_import_rejected
    ImportFailure.StorageError -> R.string.attachment_import_storage_error
}
