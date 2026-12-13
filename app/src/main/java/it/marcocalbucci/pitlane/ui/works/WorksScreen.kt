package it.marcocalbucci.pitlane.ui.works

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder as FolderIcon
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.FolderPath
import it.marcocalbucci.pitlane.ui.components.MotoTitle
import it.marcocalbucci.pitlane.ui.components.StatusBadge

/**
 * "Lavori" section, read only: the breadcrumb, then the folders and the works of the current
 * folder. A folder opens it; the system back goes one level up until the root. [state] is null
 * while loading.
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
) {
    BackHandler(enabled = state?.canGoUp == true, onBack = onUp)

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { MotoTitle(name = motorcycleName, onClick = onOpenSelector) },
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
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state != null) {
                // A new list for every folder, so it starts from the top.
                key(state.motorcycleId, state.folderId) { FolderList(state = state, onOpenFolder = onOpenFolder) }
            }
        }
    }
}

@Composable
private fun FolderList(state: WorksExplorerState, onOpenFolder: (String) -> Unit) {
    if (state.isEmpty) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                title = stringResource(R.string.works_empty_title),
                message = stringResource(R.string.works_empty_message),
                icon = Icons.Filled.FolderOpen,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(state.folders, key = { "folder-${it.id}" }) { folder ->
            FolderRow(folder = folder, onClick = { onOpenFolder(folder.id) })
            HorizontalDivider()
        }
        items(state.works, key = { "work-${it.id}" }) { work ->
            WorkRow(work = work)
            HorizontalDivider()
        }
    }
}

@Composable
private fun FolderRow(folder: Folder, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.works_open_folder), onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Not tappable yet: the work detail comes after step 6c. */
@Composable
private fun WorkRow(work: Work) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Title and status are read together by the screen reader.
            .semantics(mergeDescendants = true) {}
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
