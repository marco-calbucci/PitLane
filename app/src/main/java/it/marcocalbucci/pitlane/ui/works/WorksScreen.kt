package it.marcocalbucci.pitlane.ui.works

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.ui.components.FolderPath
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.pressScale
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

/**
 * "Lavori" section in the glass style: the active motorcycle and the actions on top, the breadcrumb,
 * then the heading and two glass cards with the folders and the works of the current folder. A folder
 * opens it; the system back goes one level up until the root. "+" creates a folder in the root, and
 * offers a work or a folder inside a folder (nothing in the root of the system one); ⋮ renames,
 * moves or deletes a folder, on its row or, for the current one, in the top bar. The ⋮ of the top
 * bar is always there: "Archivio" first, then the folder actions when they apply. The magnifier
 * before it opens the search. A work opens its detail. [state] is null while loading.
 */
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
        modifier = Modifier.pitlaneBackground(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_active_moto).uppercase(),
                            style = kickerStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        MotoTitle(name = motorcycleName, onClick = onOpenSelector)
                    }
                    RoundActionButton(
                        icon = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search_works),
                        onClick = onOpenSearch,
                    )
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
                }
                if (state != null) {
                    val rootName = stringResource(R.string.works_root)
                    FolderPath(
                        segments = state.crumbs.map { it.name ?: rootName },
                        onSegmentClick = onOpenCrumb,
                    )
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
                    FolderContent(
                        motorcycleName = motorcycleName,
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
        RoundActionButton(
            icon = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more_options),
            onClick = { open = true },
        )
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
    val source = remember { MutableInteractionSource() }
    Box {
        FloatingActionButton(
            onClick = { if (action == AddAction.NewFolder) onCreateFolder() else open = true },
            modifier = Modifier.pressScale(source),
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            interactionSource = source,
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
private fun FolderContent(
    motorcycleName: String,
    state: WorksExplorerState,
    onOpenFolder: (String) -> Unit,
    onRenameFolder: (Folder) -> Unit,
    onMoveFolder: (Folder) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onOpenWork: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            // Room to scroll the last row above the "+" button.
            .padding(top = 8.dp, bottom = if (state.canCreateHere) 88.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        WorksHeading(motorcycleName = motorcycleName)
        if (state.isEmpty) {
            WorksSection(
                kicker = stringResource(R.string.works_folders_kicker),
                title = stringResource(R.string.nav_works),
            ) {
                WorksNote(
                    title = stringResource(R.string.works_empty_title),
                    message = stringResource(
                        when (state.addAction) {
                            AddAction.NewFolder -> R.string.works_empty_message_create
                            AddAction.WorkOrFolder -> R.string.works_empty_message_add
                            AddAction.None -> R.string.works_empty_message
                        },
                    ),
                )
            }
        }
        if (state.folders.isNotEmpty()) {
            WorksSection(
                kicker = stringResource(R.string.works_folders_kicker),
                title = stringResource(R.string.works_folders_title),
                count = pluralStringResource(
                    R.plurals.works_folders_count,
                    state.folders.size,
                    state.folders.size,
                ),
            ) {
                state.folders.forEach { folder ->
                    key(folder.id) {
                        FolderRow(
                            folder = folder,
                            onClick = { onOpenFolder(folder.id) },
                            menu = if (canModify(folder)) {
                                {
                                    FolderMenu(
                                        folder = folder,
                                        onRename = onRenameFolder,
                                        onMove = onMoveFolder,
                                        onDelete = onDeleteFolder,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
                if (!state.canGoUp && state.works.isEmpty()) {
                    WorksNote(
                        title = stringResource(R.string.works_ready_title),
                        message = stringResource(R.string.works_ready_message),
                    )
                }
            }
        }
        if (state.works.isNotEmpty()) {
            WorksSection(
                kicker = stringResource(R.string.works_list_kicker),
                title = stringResource(R.string.nav_works),
                count = pluralStringResource(
                    R.plurals.works_list_count,
                    state.works.size,
                    state.works.size,
                ),
            ) {
                state.works.forEach { work ->
                    key(work.id) {
                        WorkRow(work = work, onClick = { onOpenWork(work.id) })
                    }
                }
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
