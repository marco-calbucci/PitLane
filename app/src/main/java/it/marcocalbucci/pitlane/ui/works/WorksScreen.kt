package it.marcocalbucci.pitlane.ui.works

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder as FolderIcon
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.FolderPath
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.StatusBadge

/**
 * "Lavori" section: the breadcrumb, then the folders and the works of the current folder. A folder
 * opens it; the system back goes one level up until the root. "+" creates a folder in the root, and
 * offers a work or a folder inside a folder (nothing in the root of the system one); ⋮ renames,
 * moves or deletes a folder, on its row or, for the current one, in the top bar. The ⋮ of the top
 * bar is always there: "Archivio" first, then the folder actions when they apply. The magnifier
 * before it opens the search. A work opens its
 * detail. [state] is null while loading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorksScreen(
    motorcycleName: String,
    state: WorksExplorerState?,
    onOpenSelector: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenCrumb: (Int) -> Unit,
    onUp: () -> Unit,
    onCreateFolder: () -> Unit,
    onCreateWork: () -> Unit,
    onRenameFolder: (Folder) -> Unit,
    onMoveFolder: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onOpenWork: (String) -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    BackHandler(enabled = state?.canGoUp == true, onBack = onUp)

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { MotoTitle(name = motorcycleName, onClick = onOpenSelector) },
                    actions = {
                        IconButton(onClick = onOpenSearch) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.cd_search_works),
                            )
                        }
                        val current = state?.currentFolder
                        // Keyed, so an open menu never carries over to another folder.
                        key(current?.id) {
                            WorksMenu(
                                folder = current,
                                onOpenArchive = onOpenArchive,
                                onRename = onRenameFolder,
                                onMove = onMoveFolder,
                                onDelete = onDeleteFolder,
                            )
                        }
                    },
                )
                if (state != null) {
                    val rootName = stringResource(R.string.works_root)
                    FolderPath(
                        segments = state.crumbs.map { it.name ?: rootName },
                        onSegmentClick = onOpenCrumb,
                    )
                    HorizontalDivider()
                }
            }
        },
        floatingActionButton = {
            if (state != null) {
                // Keyed, so an open menu never carries over to another folder.
                key(state.motorcycleId, state.folderId) {
                    AddButton(
                        action = state.addAction,
                        onCreateFolder = onCreateFolder,
                        onCreateWork = onCreateWork,
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state != null) {
                // A new list for every folder, so it starts from the top.
                key(state.motorcycleId, state.folderId) {
                    FolderList(
                        state = state,
                        onOpenFolder = onOpenFolder,
                        onRenameFolder = onRenameFolder,
                        onMoveFolder = onMoveFolder,
                        onDeleteFolder = onDeleteFolder,
                        onOpenWork = onOpenWork,
                    )
                }
            }
        }
    }
}

/** The ⋮ of the top bar: see [worksMenuItemsOf]. [folder] is the current one, null in the root. */
@Composable
private fun WorksMenu(
    folder: Folder?,
    onOpenArchive: () -> Unit,
    onRename: (Folder) -> Unit,
    onMove: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val items = worksMenuItemsOf(folder)
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEachIndexed { index, item ->
                // The folder actions are set apart from "Archivio".
                if (index == 1) HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                when (item) {
                                    WorksMenuItem.Archive -> R.string.works_menu_archive
                                    WorksMenuItem.Rename -> R.string.works_folder_rename
                                    WorksMenuItem.Move -> R.string.works_folder_move
                                    WorksMenuItem.Delete -> R.string.works_folder_delete
                                },
                            ),
                        )
                    },
                    onClick = {
                        open = false
                        when (item) {
                            WorksMenuItem.Archive -> onOpenArchive()
                            WorksMenuItem.Rename -> folder?.let(onRename)
                            WorksMenuItem.Move -> folder?.let(onMove)
                            WorksMenuItem.Delete -> folder?.let(onDelete)
                        }
                    },
                )
            }
        }
    }
}

/** The "+": see [AddAction]. */
@Composable
private fun AddButton(
    action: AddAction,
    onCreateFolder: () -> Unit,
    onCreateWork: () -> Unit,
) {
    if (action == AddAction.None) return
    var open by remember { mutableStateOf(false) }
    Box {
        FloatingActionButton(
            onClick = { if (action == AddAction.NewFolder) onCreateFolder() else open = true },
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(
                    if (action == AddAction.NewFolder) R.string.works_folder_new_title else R.string.works_add,
                ),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.works_new_work)) },
                onClick = {
                    open = false
                    onCreateWork()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.works_folder_new_title)) },
                onClick = {
                    open = false
                    onCreateFolder()
                },
            )
        }
    }
}

@Composable
private fun FolderList(
    state: WorksExplorerState,
    onOpenFolder: (String) -> Unit,
    onRenameFolder: (Folder) -> Unit,
    onMoveFolder: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onOpenWork: (String) -> Unit,
) {
    if (state.isEmpty) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                title = stringResource(R.string.works_empty_title),
                message = stringResource(
                    when (state.addAction) {
                        AddAction.NewFolder -> R.string.works_empty_message_create
                        AddAction.WorkOrFolder -> R.string.works_empty_message_add
                        AddAction.None -> R.string.works_empty_message
                    },
                ),
                icon = Icons.Filled.FolderOpen,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // Room to scroll the last row above the "+" button.
        contentPadding = PaddingValues(bottom = if (state.canCreateHere) 88.dp else 0.dp),
    ) {
        items(state.folders, key = { "folder-${it.id}" }) { folder ->
            FolderRow(
                folder = folder,
                onClick = { onOpenFolder(folder.id) },
                onRename = onRenameFolder,
                onMove = onMoveFolder,
                onDelete = onDeleteFolder,
            )
            HorizontalDivider()
        }
        items(state.works, key = { "work-${it.id}" }) { work ->
            WorkRow(work = work, onClick = { onOpenWork(work.id) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun FolderRow(
    folder: Folder,
    onClick: () -> Unit,
    onRename: (Folder) -> Unit,
    onMove: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.works_open_folder), onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.FolderIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (canModify(folder)) {
            FolderMenu(folder = folder, onRename = onRename, onMove = onMove, onDelete = onDelete)
        } else {
            // Same width as the menu button, so the rows stay aligned.
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The ⋮ of one folder: "Rinomina", "Sposta" and "Elimina". */
@Composable
private fun FolderMenu(
    folder: Folder,
    onRename: (Folder) -> Unit,
    onMove: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.works_folder_options, folder.name),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.works_folder_rename)) },
                onClick = {
                    open = false
                    onRename(folder)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.works_folder_move)) },
                onClick = {
                    open = false
                    onMove(folder)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.works_folder_delete)) },
                onClick = {
                    open = false
                    onDelete(folder)
                },
            )
        }
    }
}

@Composable
private fun WorkRow(work: Work, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Clickable merges the row: title and status are read together by the screen reader.
            .clickable(onClickLabel = stringResource(R.string.works_open_work), onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = work.title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        StatusBadge(status = work.status.toBadge())
    }
}
