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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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

/** Same, for the two columns of the attachments screen. */
private val CAPTIONED_THUMBNAIL_SIZE = 180.dp

/**
 * The panels of every attachment of a work, those of the steps included (photo viewer, large video,
 * deletion): drawn once, over the detail or over the attachments screen.
 */
@Composable
fun AttachmentPanels(viewModel: WorkAttachmentsViewModel, photos: FullPhotoLoader) {
    val state by viewModel.state.collectAsStateWithLifecycle()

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

/** The thumbnails in plain rows: a lazy grid cannot live inside the vertical scroll of the detail. */
@Composable
internal fun AttachmentGrid(
    tiles: List<AttachmentTile>,
    thumbnails: ThumbnailLoader,
    enabled: Boolean,
    onOpen: (AttachmentTile) -> Unit,
    onDelete: (AttachmentTile) -> Unit,
    columns: Int = COLUMNS,
    captioned: Boolean = false,
) {
    tiles.chunked(columns).forEach { rowTiles ->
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
                        captioned = captioned,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            repeat(columns - rowTiles.size) { Spacer(Modifier.weight(1f)) }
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
    captioned: Boolean,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val sizePx = with(LocalDensity.current) {
        (if (captioned) CAPTIONED_THUMBNAIL_SIZE else THUMBNAIL_SIZE).roundToPx()
    }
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
            .clip(RoundedCornerShape(16.dp))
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

        if (captioned) {
            val duration = tile.durationS?.let { " · " + AttachmentFormat.duration(it) }.orEmpty()
            Text(
                text = description + duration,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                    .padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 8.dp)
                    // The picture already carries the same description.
                    .clearAndSetSemantics {},
            )
        } else if (tile.kind == AttachmentKind.Video) {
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
