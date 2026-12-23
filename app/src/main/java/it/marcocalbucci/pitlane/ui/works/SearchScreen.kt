package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TopAppBarDefaults
import it.marcocalbucci.pitlane.ui.components.GlassCancelButton
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.maintenance.RoundIconButton
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm
import it.marcocalbucci.pitlane.ui.components.EmptyState
import it.marcocalbucci.pitlane.ui.components.StatusBadge

/**
 * Works search (secondary screen: back arrow, no bottom bar). The top bar holds the text field;
 * under it the folder filter and the status filters. With no condition only the "Cerca"
 * invitation is shown. A result opens the work detail. [onResume] asks for fresh results when the
 * screen comes back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    form: SearchForm,
    state: SearchState,
    folderOptions: List<FolderDestination>,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFolderSelected: (String?) -> Unit,
    onToggleStatus: (WorkStatus) -> Unit,
    onOpenWork: (String) -> Unit,
    onResume: () -> Unit,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onResume() }

    var folderSheetOpen by rememberSaveable { mutableStateOf(false) }
    val allFoldersLabel = stringResource(R.string.search_folder_all)
    val folderName = form.folderId?.let { id -> folderOptions.firstOrNull { it.folderId == id }?.name }

    Scaffold(
        modifier = Modifier.pitlaneBackground(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { SearchField(query = form.query, onQueryChange = onQueryChange) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    RoundIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onBack,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = form.folderId != null,
                    onClick = { folderSheetOpen = true },
                    label = {
                        Text(
                            text = if (folderName != null) {
                                stringResource(R.string.search_folder_chip, folderName)
                            } else {
                                allFoldersLabel
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                WorkStatus.entries.forEach { status ->
                    FilterChip(
                        selected = status in form.statuses,
                        onClick = { onToggleStatus(status) },
                        label = { Text(stringResource(statusLabelRes(status))) },
                    )
                }
            }
            HorizontalDivider()
            Box(modifier = Modifier.fillMaxSize()) {
                when (state) {
                    SearchState.Idle -> Centered {
                        EmptyState(
                            title = stringResource(R.string.search_idle_title),
                            message = stringResource(R.string.search_idle_message),
                            icon = Icons.Filled.Search,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    SearchState.NoResults -> Centered {
                        EmptyState(
                            title = stringResource(R.string.search_no_results_title),
                            message = stringResource(R.string.search_no_results_message),
                            icon = Icons.Filled.Search,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    SearchState.Failed -> Centered {
                        EmptyState(
                            title = stringResource(R.string.search_failed_title),
                            message = stringResource(R.string.search_failed_message),
                            icon = Icons.Filled.Search,
                            iconTint = MaterialTheme.colorScheme.error,
                        )
                    }

                    is SearchState.Results -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.items, key = { "result-${it.id}" }) { item ->
                            SearchResultRow(item = item, onClick = { onOpenWork(item.id) })
                        }
                    }
                }
            }
        }
    }

    if (folderSheetOpen) {
        SearchFolderSheet(
            options = folderOptions,
            selectedId = form.folderId,
            onSelect = { id ->
                onFolderSelected(id)
                folderSheetOpen = false
            },
            onDismissRequest = { folderSheetOpen = false },
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

/** The text field of the top bar: focused when the screen opens, "Cerca" on the keyboard hides it. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Once per screen: not again after a rotation.
    var focusDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focusDone) {
            focusRequester.requestFocus()
            focusDone = true
        }
    }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        placeholder = { Text(stringResource(R.string.search_field_hint)) },
        singleLine = true,
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.search_clear),
                    )
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun SearchResultRow(item: SearchResultItem, onClick: () -> Unit) {
    val archivedLabel = stringResource(R.string.search_result_archived)
    // "Archiviato · Motore › Cilindro": the label alone when the folder is unknown.
    val detail = listOfNotNull(archivedLabel.takeIf { item.archived }, item.pathLabel)
        .joinToString(" · ")
        .takeIf { it.isNotEmpty() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Clickable merges the row: title, status and path are read together by the screen reader.
            .pitlaneClickable(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
                onClickLabel = stringResource(R.string.works_open_work),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .background(PitlaneTheme.glass.surfaceStart)
            .border(1.dp, PitlaneTheme.glass.edge, RoundedCornerShape(16.dp))
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(status = item.status.toBadge())
        }
        detail?.let { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Choice of the folder filter: a tap on a row picks it and closes the panel. */
@Composable
private fun SearchFolderSheet(
    options: List<FolderDestination>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val allFoldersLabel = stringResource(R.string.search_folder_all)
    BottomSheetForm(
        title = stringResource(R.string.search_folder_title),
        onDismissRequest = onDismissRequest,
        actions = {
            GlassCancelButton(text = stringResource(R.string.action_close), onClick = onDismissRequest)
        },
    ) {
        // Takes only the space left by the actions, which stay visible with a long tree.
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(options, key = { "search-folder-${it.folderId.orEmpty()}" }) { option ->
                DestinationRow(
                    destination = option,
                    name = option.name ?: allFoldersLabel,
                    selected = option.folderId == selectedId,
                    enabled = true,
                    onSelect = { onSelect(option.folderId) },
                )
            }
        }
    }
}

private fun statusLabelRes(status: WorkStatus): Int = when (status) {
    WorkStatus.Todo -> R.string.work_status_todo
    WorkStatus.InProgress -> R.string.work_status_in_progress
    WorkStatus.Done -> R.string.work_status_done
}
