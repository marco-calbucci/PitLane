package it.marcocalbucci.pitlane.ui.rides

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder as FolderIcon
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.counters.currentLocale
import it.marcocalbucci.pitlane.ui.maintenance.SegmentedTabs
import java.time.ZoneId

/** What the lists of the Giri tab can ask of the screen that owns them (7m). */
data class SavedRidesActions(
    val onSelectSection: (RidesSection) -> Unit,
    val onOpenFolder: (String) -> Unit,
    val onOpenFavorite: (String) -> Unit,
    val onClearFilter: () -> Unit,
    val onOpenRide: (String) -> Unit,
    val onNewFolder: () -> Unit,
    val onRenameFolder: (RideFolder) -> Unit,
    val onDeleteFolder: (RideFolder) -> Unit,
    val onRenameFavorite: (FavoriteRoute) -> Unit,
    val onDeleteFavorite: (FavoriteRoute) -> Unit,
)

/**
 * The saved rides part of the Giri tab (7m): section tabs, then the rides, the flat folders or the
 * favorites. [state] is null while loading. Nothing here touches the recording or the recovery. The
 * "new folder" button belongs to the screen.
 */
fun LazyListScope.savedRidesItems(state: SavedRidesUiState?, actions: SavedRidesActions) {
    item(key = "saved-sections") {
        SectionTabs(
            selected = state?.selection?.section ?: RidesSection.Rides,
            onSelect = actions.onSelectSection,
        )
    }
    if (state == null) return

    when (state.selection.section) {
        RidesSection.Rides -> rideListItems(
            state = state,
            rides = state.visibleRides,
            emptyTitleRes = R.string.rides_empty_title,
            emptyMessageRes = R.string.rides_empty_message,
            actions = actions,
        )

        RidesSection.Folders -> {
            val folder = state.openFolder
            if (folder == null) {
                folderListItems(state, actions)
            } else {
                item(key = "saved-filter-header") {
                    FilterHeader(title = folder.name, onBack = actions.onClearFilter)
                }
                rideListItems(
                    state = state,
                    rides = state.visibleRides,
                    emptyTitleRes = R.string.rides_folder_empty,
                    emptyMessageRes = null,
                    actions = actions,
                )
            }
        }

        RidesSection.Favorites -> {
            val favorite = state.openFavorite
            if (favorite == null) {
                favoriteListItems(state, actions)
            } else {
                item(key = "saved-filter-header") {
                    FilterHeader(title = favorite.favorite.name, onBack = actions.onClearFilter)
                }
                rideListItems(
                    state = state,
                    rides = state.visibleRides,
                    emptyTitleRes = R.string.rides_favorite_rides_empty,
                    emptyMessageRes = null,
                    actions = actions,
                )
            }
        }
    }
}

private fun LazyListScope.rideListItems(
    state: SavedRidesUiState,
    rides: List<SavedRide>,
    emptyTitleRes: Int,
    emptyMessageRes: Int?,
    actions: SavedRidesActions,
) {
    if (rides.isEmpty()) {
        item(key = "saved-rides-empty") {
            EmptyMessage(
                title = stringResource(emptyTitleRes),
                message = emptyMessageRes?.let { stringResource(it) },
            )
        }
        return
    }
    items(rides, key = { "saved-ride-${it.id}" }) { ride ->
        RideRow(
            ride = ride,
            folderName = state.folderNames[ride.rideFolderId].orEmpty(),
            favoriteName = ride.favoriteRouteId?.let { state.favoriteNames[it] },
            onClick = { actions.onOpenRide(ride.id) },
        )
    }
}

private fun LazyListScope.folderListItems(state: SavedRidesUiState, actions: SavedRidesActions) {
    items(state.folders, key = { "saved-folder-${it.folder.id}" }) { row ->
        FolderItem(
            row = row,
            onOpen = { actions.onOpenFolder(row.folder.id) },
            onRename = { actions.onRenameFolder(row.folder) },
            onDelete = { actions.onDeleteFolder(row.folder) },
        )
    }
}

private fun LazyListScope.favoriteListItems(state: SavedRidesUiState, actions: SavedRidesActions) {
    if (state.favorites.isEmpty()) {
        item(key = "saved-favorites-empty") {
            EmptyMessage(
                title = stringResource(R.string.rides_favorites_empty_title),
                message = stringResource(R.string.rides_favorites_empty_message),
            )
        }
        return
    }
    items(state.favorites, key = { "saved-favorite-${it.favorite.id}" }) { row ->
        FavoriteItem(
            row = row,
            onOpen = { actions.onOpenFavorite(row.favorite.id) },
            onRename = { actions.onRenameFavorite(row.favorite) },
            onDelete = { actions.onDeleteFavorite(row.favorite) },
        )
    }
}

@Composable
private fun SectionTabs(selected: RidesSection, onSelect: (RidesSection) -> Unit) {
    SegmentedTabs(
        labels = RidesSection.entries.map { stringResource(it.labelRes()) },
        selectedIndex = selected.ordinal,
        onSelect = { onSelect(RidesSection.entries[it]) },
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

private fun RidesSection.labelRes(): Int = when (this) {
    RidesSection.Rides -> R.string.rides_section_rides
    RidesSection.Folders -> R.string.rides_section_folders
    RidesSection.Favorites -> R.string.rides_section_favorites
}

@Composable
private fun FilterHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.rides_filter_back),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun EmptyMessage(title: String, message: String?) {
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RideRow(ride: SavedRide, folderName: String, favoriteName: String?, onClick: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = currentLocale()
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
        onClickLabel = stringResource(R.string.rides_open_ride),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.rides_row_title,
                        RideSummaryFormat.date(ride.startedAt, zone),
                        RideSummaryFormat.time(ride.startedAt, zone),
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(
                        R.string.rides_row_summary,
                        RideSummaryFormat.distanceKm(ride.summary.distanceM, locale),
                        RideSummaryFormat.duration(ride.summary.totalS),
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = if (favoriteName == null) {
                        folderName
                    } else {
                        stringResource(R.string.rides_row_place, folderName, favoriteName)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FolderItem(row: FolderRow, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    PlaceRow(
        icon = Icons.Filled.FolderIcon,
        name = row.folder.name,
        detail = null,
        rideCount = row.rideCount,
        openLabel = stringResource(R.string.rides_open_folder),
        onOpen = onOpen,
    ) {
        // "Senza cartella" (system) can be renamed but never deleted.
        RowMenu(
            contentDescription = stringResource(R.string.rides_folder_options, row.folder.name),
            canDelete = !row.folder.isSystem,
            onRename = onRename,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun FavoriteItem(row: FavoriteRow, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val locale = currentLocale()
    // Derived from the favorite's rides: it can be a ride of another motorcycle.
    val reference = row.reference
    PlaceRow(
        icon = Icons.Filled.Star,
        name = row.favorite.name,
        detail = if (reference == null) {
            stringResource(R.string.rides_favorite_no_reference)
        } else {
            stringResource(
                R.string.rides_favorite_reference,
                RideSummaryFormat.date(reference.startedAt, zone),
                RideSummaryFormat.distanceKm(reference.summary.distanceM, locale),
            )
        },
        rideCount = row.rideCount,
        openLabel = stringResource(R.string.rides_open_favorite),
        onOpen = onOpen,
    ) {
        RowMenu(
            contentDescription = stringResource(R.string.rides_favorite_options, row.favorite.name),
            canDelete = true,
            onRename = onRename,
            onDelete = onDelete,
        )
    }
}

/** A folder or a favorite: icon tile, name, details and number of rides, then its menu. */
@Composable
private fun PlaceRow(
    icon: ImageVector,
    name: String,
    detail: String?,
    rideCount: Int,
    openLabel: String,
    onOpen: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tileShape = RoundedCornerShape(12.dp)
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .pitlaneClickable(
                        onClick = onOpen,
                        shape = RoundedCornerShape(16.dp),
                        onClickLabel = openLabel,
                        pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
                    )
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(tileShape)
                        .background(primary.copy(alpha = 0.1f))
                        .border(1.dp, primary.copy(alpha = 0.2f), tileShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = primary)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (detail != null) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = pluralStringResource(R.plurals.rides_count, rideCount, rideCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            menu()
        }
    }
}

@Composable
private fun RowMenu(contentDescription: String, canDelete: Boolean, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(imageVector = Icons.Filled.MoreVert, contentDescription = contentDescription)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rides_menu_rename)) },
                onClick = {
                    open = false
                    onRename()
                },
            )
            if (canDelete) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rides_menu_delete)) },
                    onClick = {
                        open = false
                        onDelete()
                    },
                )
            }
        }
    }
}
