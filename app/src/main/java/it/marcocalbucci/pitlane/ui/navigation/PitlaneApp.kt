package it.marcocalbucci.pitlane.ui.navigation

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.recovery.RideRecoveryState
import it.marcocalbucci.pitlane.ride.RideFinishState
import it.marcocalbucci.pitlane.ui.backup.BackupImportDialog
import it.marcocalbucci.pitlane.ui.counters.CountersScreen
import it.marcocalbucci.pitlane.ui.counters.CountersViewModel
import it.marcocalbucci.pitlane.ui.counters.HomeViewModel
import it.marcocalbucci.pitlane.ui.counters.NewReadingSheet
import it.marcocalbucci.pitlane.ui.counters.ReadingFormViewModel
import it.marcocalbucci.pitlane.ui.maintenance.ClosureSheet
import it.marcocalbucci.pitlane.ui.maintenance.ClosureViewModel
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceDetailScreen
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceDetailViewModel
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceFormSheet
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceFormViewModel
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceHistoryTab
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceHistoryViewModel
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceListViewModel
import it.marcocalbucci.pitlane.ui.maintenance.MaintenanceScreen
import it.marcocalbucci.pitlane.ui.maintenance.ReactivationSheet
import it.marcocalbucci.pitlane.ui.maintenance.ReactivationViewModel
import it.marcocalbucci.pitlane.ui.moto.MotoFormViewModel
import it.marcocalbucci.pitlane.ui.moto.MotoSelectorSheet
import it.marcocalbucci.pitlane.ui.moto.MotoSessionState
import it.marcocalbucci.pitlane.ui.moto.MotoSessionViewModel
import it.marcocalbucci.pitlane.ui.moto.SettingsViewModel
import it.marcocalbucci.pitlane.ui.recovery.RideRecoveryDialog
import it.marcocalbucci.pitlane.ui.recovery.RideRecoveryViewModel
import it.marcocalbucci.pitlane.ui.rides.RideChoiceKind
import it.marcocalbucci.pitlane.ui.rides.RideChoiceRequest
import it.marcocalbucci.pitlane.ui.rides.RideChoiceSheet
import it.marcocalbucci.pitlane.ui.rides.RideChoiceViewModel
import it.marcocalbucci.pitlane.ui.rides.RideDeleteKind
import it.marcocalbucci.pitlane.ui.rides.RideDeleteRequest
import it.marcocalbucci.pitlane.ui.rides.RideDeleteSheet
import it.marcocalbucci.pitlane.ui.rides.RideDeleteViewModel
import it.marcocalbucci.pitlane.ui.rides.RideDetailScreen
import it.marcocalbucci.pitlane.ui.rides.RideDetailUiState
import it.marcocalbucci.pitlane.ui.rides.RideDetailViewModel
import it.marcocalbucci.pitlane.ui.rides.RideFinishDialog
import it.marcocalbucci.pitlane.ui.rides.RideNameKind
import it.marcocalbucci.pitlane.ui.rides.RideNameRequest
import it.marcocalbucci.pitlane.ui.rides.RideNameSheet
import it.marcocalbucci.pitlane.ui.rides.RideNameViewModel
import it.marcocalbucci.pitlane.ui.rides.RideNotesSheet
import it.marcocalbucci.pitlane.ui.rides.RideNotesViewModel
import it.marcocalbucci.pitlane.ui.rides.RideSessionViewModel
import it.marcocalbucci.pitlane.ui.rides.RidesScreen
import it.marcocalbucci.pitlane.ui.rides.SavedRidesActions
import it.marcocalbucci.pitlane.ui.rides.SavedRidesViewModel
import it.marcocalbucci.pitlane.ui.rides.rideFavoriteOptions
import it.marcocalbucci.pitlane.ui.rides.rideFolderOptions
import it.marcocalbucci.pitlane.ui.screens.HomeScreen
import it.marcocalbucci.pitlane.ui.screens.MotorcycleEditScreen
import it.marcocalbucci.pitlane.ui.screens.MotorcyclesScreen
import it.marcocalbucci.pitlane.ui.screens.SettingsScreen
import it.marcocalbucci.pitlane.ui.welcome.WelcomeScreen
import it.marcocalbucci.pitlane.ui.works.ArchiveScreen
import it.marcocalbucci.pitlane.ui.works.ArchiveViewModel
import it.marcocalbucci.pitlane.ui.works.AttachmentPanels
import it.marcocalbucci.pitlane.ui.works.WorkAttachmentsScreen
import it.marcocalbucci.pitlane.ui.works.ChecklistBlock
import it.marcocalbucci.pitlane.ui.works.DisassemblyBlock
import it.marcocalbucci.pitlane.ui.works.DisassemblyStepRequest
import it.marcocalbucci.pitlane.ui.works.DisassemblyStepSheet
import it.marcocalbucci.pitlane.ui.works.DisassemblyStepViewModel
import it.marcocalbucci.pitlane.ui.works.FolderDeleteSheet
import it.marcocalbucci.pitlane.ui.works.FolderDeleteViewModel
import it.marcocalbucci.pitlane.ui.works.FolderDeletion
import it.marcocalbucci.pitlane.ui.works.FolderMoveRequest
import it.marcocalbucci.pitlane.ui.works.FolderMoveSheet
import it.marcocalbucci.pitlane.ui.works.FolderMoveViewModel
import it.marcocalbucci.pitlane.ui.works.FolderNameRequest
import it.marcocalbucci.pitlane.ui.works.FolderNameSheet
import it.marcocalbucci.pitlane.ui.works.FolderNameViewModel
import it.marcocalbucci.pitlane.ui.works.SearchScreen
import it.marcocalbucci.pitlane.ui.works.SearchViewModel
import it.marcocalbucci.pitlane.ui.works.WorkAttachmentsViewModel
import it.marcocalbucci.pitlane.ui.works.WorkChecklistViewModel
import it.marcocalbucci.pitlane.ui.works.WorkDetailScreen
import it.marcocalbucci.pitlane.ui.works.WorkDetailState
import it.marcocalbucci.pitlane.ui.works.WorkDetailViewModel
import it.marcocalbucci.pitlane.ui.works.WorkDisassemblyViewModel
import it.marcocalbucci.pitlane.ui.works.WorkFormRequest
import it.marcocalbucci.pitlane.ui.works.WorkFormSheet
import it.marcocalbucci.pitlane.ui.works.WorkFormViewModel
import it.marcocalbucci.pitlane.ui.works.WorkMoveRequest
import it.marcocalbucci.pitlane.ui.works.WorkMoveSheet
import it.marcocalbucci.pitlane.ui.works.WorkMoveViewModel
import it.marcocalbucci.pitlane.ui.works.WorkTextKind
import it.marcocalbucci.pitlane.ui.works.WorkTextRequest
import it.marcocalbucci.pitlane.ui.works.WorkTextSheet
import it.marcocalbucci.pitlane.ui.works.WorkTextViewModel
import it.marcocalbucci.pitlane.ui.works.WorksExplorerViewModel
import it.marcocalbucci.pitlane.ui.works.WorksScreen
import java.util.UUID

/**
 * App root. Shows, depending on the motorcycles: nothing while loading, the mandatory Welcome screen
 * when there is no motorcycle, or the app (bottom bar with the 5 sections and the navigation graph).
 */
@Composable
fun PitlaneApp(container: AppContainer) {
    // Owned by the activity: one instance for the whole app.
    val session: MotoSessionViewModel = viewModel(factory = MotoSessionViewModel.factory(container))
    val sessionState by session.state.collectAsStateWithLifecycle()

    // The check for a ride left in `recording` (7k) starts here; its dialog is drawn by MainContent (7l).
    val recovery: RideRecoveryViewModel = viewModel(factory = RideRecoveryViewModel.factory(container))

    // Import of a backup: picker and dialogs live at the root, so they survive the switch from Welcome
    // to the app. A null motorcycle (Welcome) replaces nothing.
    val importController = container.backupImportController
    val importState by importController.state.collectAsStateWithLifecycle()
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importController.start(uri.toString(), (sessionState as? MotoSessionState.Ready)?.active?.id)
        }
    }
    val importBackup: () -> Unit = {
        try {
            openBackup.launch(
                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"),
            )
        } catch (_: ActivityNotFoundException) {
            importController.onPickerUnavailable()
        }
    }

    when (val current = sessionState) {
        MotoSessionState.Loading -> Box(modifier = Modifier.fillMaxSize())

        MotoSessionState.NoMotorcycle -> {
            // The key survives rotation but is new each time this branch is entered again
            // (e.g. after deleting the last motorcycle), so the form always starts blank.
            val formKey = rememberSaveable { UUID.randomUUID().toString() }
            val formViewModel: MotoFormViewModel = viewModel(
                key = "welcome-$formKey",
                factory = MotoFormViewModel.factory(container, null),
            )
            WelcomeScreen(viewModel = formViewModel, onImportBackup = importBackup)
        }

        is MotoSessionState.Ready -> MainContent(
            container = container,
            session = session,
            recovery = recovery,
            state = current,
            onImportBackup = importBackup,
        )
    }

    BackupImportDialog(
        state = importState,
        onConfirm = importController::confirm,
        onDismiss = importController::dismiss,
    )
}

@Composable
private fun MainContent(
    container: AppContainer,
    session: MotoSessionViewModel,
    recovery: RideRecoveryViewModel,
    state: MotoSessionState.Ready,
    onImportBackup: () -> Unit,
) {
    val navController = rememberNavController()

    // Start and end of a GPS ride (7l): one instance for the app, so a ride keeps being followed while the
    // user moves around. It reads the recovery state to refuse a start while a ride is waiting.
    val rideSession: RideSessionViewModel = viewModel(
        factory = RideSessionViewModel.factory(
            container = container,
            recoveryState = { recovery.state.value },
            refreshRecovery = recovery::refresh,
        ),
    )
    val recoveryState by recovery.state.collectAsStateWithLifecycle()
    val recoveryFinish by recovery.finish.collectAsStateWithLifecycle()
    val recoveryFailed by recovery.failed.collectAsStateWithLifecycle()
    val recoveryPending = recoveryState is RideRecoveryState.SaveOrDiscard ||
        recoveryState is RideRecoveryState.DiscardOnly
    // "Più tardi": the dialog stays closed until the user opens it again from the Giri tab or the state changes.
    var recoveryDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(recoveryPending) { if (!recoveryPending) recoveryDismissed = false }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { currentDestination.isOn(it) }
    var selectorOpen by rememberSaveable { mutableStateOf(false) }
    // Token of the open new-reading panel (null = closed): a new one at every opening, so the panel's
    // ViewModel is new each time and the fields always start empty; it survives rotation.
    var readingSheetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val today = container.timeProvider.today()
    val openReadingSheet = { readingSheetKey = UUID.randomUUID().toString() }
    // Opened from the list and from the Home: a double tap never stacks two copies of the detail.
    val openMaintenance: (String) -> Unit = { id ->
        navController.navigate(MaintenanceDetailRoute(id)) { launchSingleTop = true }
    }
    // Opened from the works explorer and from the history of the maintenances.
    val openWork: (String) -> Unit = { id ->
        navController.navigate(WorkDetailRoute(id)) { launchSingleTop = true }
    }
    // Opened from the saved rides of the Giri tab (7m): a double tap never stacks two copies of the detail.
    val openRide: (String) -> Unit = { id ->
        navController.navigate(RideDetailRoute(id)) { launchSingleTop = true }
    }
    // Same pattern for the new-maintenance sheet (5c-1): a new token at every opening.
    var maintenanceSheetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val openMaintenanceSheet = { maintenanceSheetKey = UUID.randomUUID().toString() }

    Scaffold(
        // Insets are handled by the bottom bar and by each screen's top bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                PitlaneBottomBar(
                    selectedIndex = TopLevelDestination.entries.indexOfFirst { currentDestination.isOn(it) },
                    onSelect = { destination -> navController.navigateToTopLevel(destination) },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<HomeRoute> {
                // Keyed on the moto id and on usesHours: the use case captures both when it is built.
                val homeViewModel: HomeViewModel = viewModel(
                    key = "home-${state.active.id}-${state.active.usesHours}",
                    factory = HomeViewModel.factory(container, state.active),
                )
                val homeState by homeViewModel.state.collectAsStateWithLifecycle()
                HomeScreen(
                    motorcycle = state.active,
                    state = homeState,
                    today = today,
                    onOpenSelector = { selectorOpen = true },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onUpdateCounters = openReadingSheet,
                    onOpenMaintenance = openMaintenance,
                    onOpenWork = openWork,
                    onOpenRide = openRide,
                    // The GPS start (permissions, odometer switch) lives only in the Giri tab.
                    onStartRide = { navController.navigateToTopLevel(TopLevelDestination.Rides) },
                    onOpenMaintenanceList = { navController.navigateToTopLevel(TopLevelDestination.Maintenance) },
                    onOpenWorks = { navController.navigateToTopLevel(TopLevelDestination.Works) },
                    onOpenRides = { navController.navigateToTopLevel(TopLevelDestination.Rides) },
                )
            }
            composable<MaintenanceRoute> {
                val listViewModel: MaintenanceListViewModel = viewModel(
                    key = "maintenance-list-${state.active.id}-${state.active.usesHours}",
                    factory = MaintenanceListViewModel.factory(container, state.active),
                )
                val listState by listViewModel.state.collectAsStateWithLifecycle()
                MaintenanceScreen(
                    motorcycleName = state.active.name,
                    state = listState,
                    onOpenSelector = { selectorOpen = true },
                    onAdd = openMaintenanceSheet,
                    onOpen = openMaintenance,
                    // Built only while the tab is shown; the filters live as long as the section.
                    history = {
                        val historyViewModel: MaintenanceHistoryViewModel = viewModel(
                            key = "maintenance-history-${state.active.id}",
                            factory = MaintenanceHistoryViewModel.factory(container, state.active.id),
                        )
                        val historyState by historyViewModel.state.collectAsStateWithLifecycle()
                        MaintenanceHistoryTab(
                            state = historyState,
                            usesHours = state.active.usesHours,
                            today = today,
                            onTitleChange = historyViewModel::onTitleChange,
                            onFromChange = historyViewModel::onFromChange,
                            onToChange = historyViewModel::onToChange,
                            onClearFilters = historyViewModel::clearFilters,
                            onOpenWork = openWork,
                        )
                    },
                )
            }
            composable<MaintenanceDetailRoute> { entry ->
                val route = entry.toRoute<MaintenanceDetailRoute>()
                // Scope: this back stack entry. Keyed like the list: the use case captures the moto.
                val detailViewModel: MaintenanceDetailViewModel = viewModel(
                    key = "maintenance-detail-${state.active.id}-${state.active.usesHours}-${route.id}",
                    factory = MaintenanceDetailViewModel.factory(container, state.active, route.id),
                )
                val detailState by detailViewModel.state.collectAsStateWithLifecycle()
                // Token of the open edit panel (null = closed): a new one at every opening.
                var editSheetKey by rememberSaveable { mutableStateOf<String?>(null) }
                // Same for the closure panel. The token stays after a closure, until the screen is gone.
                var closeSheetKey by rememberSaveable { mutableStateOf<String?>(null) }
                var closureDone by rememberSaveable { mutableStateOf(false) }
                // And for the reactivation panel of a suspended one.
                var reactivationSheetKey by rememberSaveable { mutableStateOf<String?>(null) }
                var reactivationDone by rememberSaveable { mutableStateOf(false) }
                MaintenanceDetailScreen(
                    state = detailState,
                    usesHours = state.active.usesHours,
                    closureStarted = closeSheetKey != null,
                    onCloseMaintenance = {
                        closureDone = false
                        closeSheetKey = UUID.randomUUID().toString()
                    },
                    reactivationStarted = reactivationSheetKey != null,
                    onReactivate = {
                        reactivationDone = false
                        reactivationSheetKey = UUID.randomUUID().toString()
                    },
                    onBack = { navController.popBackStack() },
                    onEdit = { editSheetKey = UUID.randomUUID().toString() },
                    onDelete = detailViewModel::delete,
                    // By route, so it cannot pop a second screen if the user already went back.
                    onDeleted = { navController.popBackStack<MaintenanceDetailRoute>(inclusive = true) },
                    onOpenWork = openWork,
                )
                editSheetKey?.let { sheetKey ->
                    // Scope: this back stack entry; the token keeps every opening clean.
                    val editViewModel: MaintenanceFormViewModel = viewModel(
                        key = "maintenance-edit-${state.active.id}-${state.active.usesHours}-${route.id}-$sheetKey",
                        factory = MaintenanceFormViewModel.factory(container, state.active, route.id),
                    )
                    MaintenanceFormSheet(
                        viewModel = editViewModel,
                        usesHours = state.active.usesHours,
                        onDismissRequest = { editSheetKey = null },
                    )
                }
                closeSheetKey?.takeIf { !closureDone }?.let { sheetKey ->
                    val closureViewModel: ClosureViewModel = viewModel(
                        key = "maintenance-close-${state.active.id}-${state.active.usesHours}-${route.id}-$sheetKey",
                        factory = ClosureViewModel.factory(container, state.active, route.id),
                    )
                    ClosureSheet(
                        viewModel = closureViewModel,
                        usesHours = state.active.usesHours,
                        onDismissRequest = { closeSheetKey = null },
                        // Back to the Home or the list, whichever opened the detail.
                        onClosed = {
                            closureDone = true
                            navController.popBackStack<MaintenanceDetailRoute>(inclusive = true)
                        },
                    )
                }
                reactivationSheetKey?.takeIf { !reactivationDone }?.let { sheetKey ->
                    val reactivationViewModel: ReactivationViewModel = viewModel(
                        key = "maintenance-reactivate-${state.active.id}-${state.active.usesHours}-${route.id}-$sheetKey",
                        factory = ReactivationViewModel.factory(container, route.id),
                    )
                    ReactivationSheet(
                        viewModel = reactivationViewModel,
                        usesHours = state.active.usesHours,
                        onDismissRequest = { reactivationSheetKey = null },
                        onReactivated = {
                            reactivationDone = true
                            navController.popBackStack<MaintenanceDetailRoute>(inclusive = true)
                        },
                    )
                }
            }
            composable<WorksRoute> {
                // Not keyed on the moto: one explorer per back stack entry, which resets itself.
                val worksViewModel: WorksExplorerViewModel = viewModel(
                    factory = WorksExplorerViewModel.factory(container),
                )
                val worksState by worksViewModel.state.collectAsStateWithLifecycle()
                // Never the folder of the previous motorcycle, not even for a frame.
                val shownState = worksState?.takeIf { it.motorcycleId == state.active.id }
                // Open folder panels (null = closed), each with a new token at every opening.
                var nameRequest by rememberSaveable { mutableStateOf<FolderNameRequest?>(null) }
                var deletion by rememberSaveable { mutableStateOf<FolderDeletion?>(null) }
                var moveRequest by rememberSaveable { mutableStateOf<FolderMoveRequest?>(null) }
                var workRequest by rememberSaveable { mutableStateOf<WorkFormRequest?>(null) }
                // Also after a process restore, before the deletion can be confirmed; a closed panel
                // clears the expectation.
                LaunchedEffect(deletion) { worksViewModel.expectDeletion(deletion) }
                WorksScreen(
                    motorcycleName = state.active.name,
                    state = shownState,
                    onOpenSelector = { selectorOpen = true },
                    onOpenFolder = worksViewModel::openFolder,
                    onOpenWork = openWork,
                    // A double tap never stacks two copies of the archive.
                    onOpenArchive = { navController.navigate(ArchiveRoute) { launchSingleTop = true } },
                    // Same for the search.
                    onOpenSearch = { navController.navigate(SearchRoute) { launchSingleTop = true } },
                    onOpenCrumb = worksViewModel::openCrumb,
                    onUp = worksViewModel::goUp,
                    onCreateFolder = {
                        shownState?.let { shown ->
                            nameRequest = FolderNameRequest(
                                token = UUID.randomUUID().toString(),
                                motorcycleId = shown.motorcycleId,
                                parentId = shown.folderId,
                                folderId = null,
                                initialName = "",
                            )
                        }
                    },
                    onCreateWork = {
                        val shown = shownState
                        val folderId = shown?.folderId
                        if (shown != null && folderId != null) {
                            workRequest = WorkFormRequest(
                                token = UUID.randomUUID().toString(),
                                motorcycleId = shown.motorcycleId,
                                usesHours = state.active.usesHours,
                                folderId = folderId,
                            )
                        }
                    },
                    onRenameFolder = { folder ->
                        nameRequest = FolderNameRequest(
                            token = UUID.randomUUID().toString(),
                            motorcycleId = folder.motorcycleId,
                            parentId = folder.parentId,
                            folderId = folder.id,
                            initialName = folder.name,
                        )
                    },
                    onMoveFolder = { folder ->
                        moveRequest = FolderMoveRequest(
                            token = UUID.randomUUID().toString(),
                            motorcycleId = folder.motorcycleId,
                            folderId = folder.id,
                            name = folder.name,
                        )
                    },
                    onDeleteFolder = { folder ->
                        deletion = FolderDeletion(
                            token = UUID.randomUUID().toString(),
                            motorcycleId = folder.motorcycleId,
                            folderId = folder.id,
                            parentId = folder.parentId,
                            name = folder.name,
                        )
                    },
                )
                workRequest?.takeIf { it.motorcycleId == state.active.id }?.let { request ->
                    val workViewModel: WorkFormViewModel = viewModel(
                        key = "work-form-${request.token}",
                        factory = WorkFormViewModel.factory(container, state.active, request),
                    )
                    WorkFormSheet(
                        viewModel = workViewModel,
                        usesHours = request.usesHours,
                        onDismissRequest = { workRequest = null },
                        motorcycleName = state.active.name,
                    )
                }
                nameRequest?.let { request ->
                    val nameViewModel: FolderNameViewModel = viewModel(
                        key = "folder-name-${request.token}",
                        factory = FolderNameViewModel.factory(container, request),
                    )
                    FolderNameSheet(
                        viewModel = nameViewModel,
                        isRename = request.isRename,
                        onDismissRequest = { nameRequest = null },
                    )
                }
                deletion?.let { target ->
                    val deleteViewModel: FolderDeleteViewModel = viewModel(
                        key = "folder-delete-${target.token}",
                        factory = FolderDeleteViewModel.factory(container, target.folderId),
                    )
                    FolderDeleteSheet(
                        viewModel = deleteViewModel,
                        folderName = target.name,
                        onDismissRequest = { deletion = null },
                        onDeleted = {
                            worksViewModel.onFolderDeleted(target)
                            deletion = null
                        },
                    )
                }
                moveRequest?.let { request ->
                    val moveViewModel: FolderMoveViewModel = viewModel(
                        key = "folder-move-${request.token}",
                        factory = FolderMoveViewModel.factory(container, request),
                    )
                    FolderMoveSheet(
                        viewModel = moveViewModel,
                        folderName = request.name,
                        onDismissRequest = { moveRequest = null },
                    )
                }
            }
            composable<ArchiveRoute> {
                // The motorcycle the archive was opened for: if another one becomes active, leave.
                val openedFor = rememberSaveable { state.active.id }
                if (openedFor != state.active.id) {
                    LaunchedEffect(Unit) { navController.popBackStack<ArchiveRoute>(inclusive = true) }
                } else {
                    // Scope: this back stack entry.
                    val archiveViewModel: ArchiveViewModel = viewModel(
                        key = "archive-$openedFor",
                        factory = ArchiveViewModel.factory(container, openedFor),
                    )
                    val archiveState by archiveViewModel.state.collectAsStateWithLifecycle()
                    ArchiveScreen(
                        state = archiveState,
                        onBack = { navController.popBackStack() },
                        onOpenWork = openWork,
                    )
                }
            }
            composable<SearchRoute> {
                // The motorcycle the search was opened for: if another one becomes active, leave.
                val openedFor = rememberSaveable { state.active.id }
                if (openedFor != state.active.id) {
                    LaunchedEffect(Unit) { navController.popBackStack<SearchRoute>(inclusive = true) }
                } else {
                    // Scope: this back stack entry.
                    val searchViewModel: SearchViewModel = viewModel(
                        key = "search-$openedFor",
                        factory = SearchViewModel.factory(container, openedFor),
                    )
                    val searchForm by searchViewModel.form.collectAsStateWithLifecycle()
                    val searchState by searchViewModel.state.collectAsStateWithLifecycle()
                    val folderOptions by searchViewModel.folderOptions.collectAsStateWithLifecycle()
                    SearchScreen(
                        form = searchForm,
                        state = searchState,
                        folderOptions = folderOptions,
                        onBack = { navController.popBackStack() },
                        onQueryChange = searchViewModel::onQueryChange,
                        onFolderSelected = searchViewModel::onFolderSelected,
                        onToggleStatus = searchViewModel::onToggleStatus,
                        onOpenWork = openWork,
                        onResume = searchViewModel::refresh,
                    )
                }
            }
            composable<WorkDetailRoute> { entry ->
                val route = entry.toRoute<WorkDetailRoute>()
                // The motorcycle the detail was opened for: if another one becomes active, leave.
                val openedFor = rememberSaveable { state.active.id }
                if (openedFor != state.active.id) {
                    LaunchedEffect(Unit) { navController.popBackStack<WorkDetailRoute>(inclusive = true) }
                } else {
                    // Scope: this back stack entry.
                    val detailViewModel: WorkDetailViewModel = viewModel(
                        key = "work-detail-$openedFor-${route.id}",
                        factory = WorkDetailViewModel.factory(container, openedFor, route.id),
                    )
                    val detailState by detailViewModel.state.collectAsStateWithLifecycle()
                    // The open edit panel (null = closed), with a new token at every opening.
                    var editRequest by rememberSaveable { mutableStateOf<WorkFormRequest?>(null) }
                    // Same for the move panel.
                    var workMoveRequest by rememberSaveable { mutableStateOf<WorkMoveRequest?>(null) }
                    val checklistViewModel: WorkChecklistViewModel = viewModel(
                        key = "work-checklist-$openedFor-${route.id}",
                        factory = WorkChecklistViewModel.factory(container, route.id),
                    )
                    val disassemblyViewModel: WorkDisassemblyViewModel = viewModel(
                        key = "work-disassembly-$openedFor-${route.id}",
                        factory = WorkDisassemblyViewModel.factory(container, route.id),
                    )
                    val attachmentsViewModel: WorkAttachmentsViewModel = viewModel(
                        key = "work-attachments-$openedFor-${route.id}",
                        factory = WorkAttachmentsViewModel.factory(container, route.id),
                    )
                    val attachmentsState by attachmentsViewModel.state.collectAsStateWithLifecycle()
                    // Registered whatever the detail shows: a result can arrive after a process restart.
                    val takePicture = rememberLauncherForActivityResult(
                        ActivityResultContracts.TakePicture(),
                    ) { saved -> attachmentsViewModel.onCaptureResult(saved) }
                    val pickMedia = rememberLauncherForActivityResult(
                        ActivityResultContracts.PickVisualMedia(),
                    ) { uri -> attachmentsViewModel.onPicked(uri) }
                    val cameraRequest = attachmentsState.cameraRequest
                    LaunchedEffect(cameraRequest) {
                        if (cameraRequest != null) {
                            try {
                                takePicture.launch(Uri.parse(cameraRequest))
                                attachmentsViewModel.onCameraLaunched()
                            } catch (_: ActivityNotFoundException) {
                                attachmentsViewModel.onCameraUnavailable()
                            }
                        }
                    }
                    // Same for the single-field panel.
                    var textRequest by rememberSaveable { mutableStateOf<WorkTextRequest?>(null) }
                    val openTextSheet: (WorkTextKind, String, String) -> Unit = { kind, targetId, text ->
                        detailViewModel.clearErrors()
                        checklistViewModel.clearError()
                        disassemblyViewModel.clearError()
                        attachmentsViewModel.clearError()
                        textRequest = WorkTextRequest(UUID.randomUUID().toString(), kind, targetId, text)
                    }
                    // The open step panel (null = closed), with a new token at every opening.
                    var stepRequest by rememberSaveable { mutableStateOf<DisassemblyStepRequest?>(null) }
                    val openStepSheet: (DisassemblyStepRequest) -> Unit = { request ->
                        detailViewModel.clearErrors()
                        checklistViewModel.clearError()
                        disassemblyViewModel.clearError()
                        attachmentsViewModel.clearError()
                        stepRequest = request
                    }
                    // A null step is the work itself.
                    val takePhoto: (String?) -> Unit = { stepId -> attachmentsViewModel.takePhoto(stepId) }
                    val pickFromGallery: (String?) -> Unit = { stepId ->
                        if (attachmentsViewModel.startPicking(stepId)) {
                            try {
                                pickMedia.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                                    ),
                                )
                            } catch (_: ActivityNotFoundException) {
                                attachmentsViewModel.onGalleryUnavailable()
                            }
                        }
                    }
                    // The attachments are a second view of this entry: same ViewModel and launchers.
                    var showAttachments by rememberSaveable { mutableStateOf(false) }
                    val detailScroll = rememberScrollState()
                    val attachmentsWork = (detailState as? WorkDetailState.Loaded)?.takeIf { showAttachments }
                    if (attachmentsWork != null) {
                        BackHandler { showAttachments = false }
                        WorkAttachmentsScreen(
                            motorcycleName = state.active.name,
                            work = attachmentsWork,
                            usesHours = state.active.usesHours,
                            viewModel = attachmentsViewModel,
                            thumbnails = container.thumbnailLoader,
                            onBack = { showAttachments = false },
                            onTakePhoto = { takePhoto(null) },
                            onPickFromGallery = { pickFromGallery(null) },
                        )
                    } else WorkDetailScreen(
                        state = detailState,
                        motorcycleName = state.active.name,
                        scrollState = detailScroll,
                        attachmentCount = attachmentsState.tiles.size.takeIf { attachmentsState.loaded },
                        onOpenAttachments = { showAttachments = true },
                        usesHours = state.active.usesHours,
                        onBack = { navController.popBackStack() },
                        onEdit = {
                            (detailState as? WorkDetailState.Loaded)?.let { loaded ->
                                detailViewModel.clearErrors()
                                editRequest = WorkFormRequest(
                                    token = UUID.randomUUID().toString(),
                                    motorcycleId = openedFor,
                                    usesHours = state.active.usesHours,
                                    folderId = loaded.detail.entry.work.folderId,
                                    workId = route.id,
                                )
                            }
                        },
                        onMove = {
                            (detailState as? WorkDetailState.Loaded)?.let { loaded ->
                                detailViewModel.clearErrors()
                                workMoveRequest = WorkMoveRequest(
                                    token = UUID.randomUUID().toString(),
                                    motorcycleId = openedFor,
                                    workId = route.id,
                                    title = loaded.detail.entry.work.title,
                                    folderId = loaded.detail.entry.work.folderId,
                                )
                            }
                        },
                        onArchive = detailViewModel::archive,
                        onRestore = detailViewModel::restore,
                        onDelete = detailViewModel::askDelete,
                        onConfirmDelete = detailViewModel::confirmDelete,
                        onDismissDelete = detailViewModel::dismissDelete,
                        // By route, so it cannot pop a second screen if the user already went back.
                        onDeleted = { navController.popBackStack<WorkDetailRoute>(inclusive = true) },
                        onStatusChange = detailViewModel::changeStatus,
                        checklist = { enabled ->
                            ChecklistBlock(
                                viewModel = checklistViewModel,
                                enabled = enabled,
                                onAdd = { openTextSheet(WorkTextKind.NewChecklistItem, route.id, "") },
                                onEdit = { itemId, text ->
                                    openTextSheet(WorkTextKind.EditChecklistItem, itemId, text)
                                },
                            )
                        },
                        disassembly = { enabled ->
                            DisassemblyBlock(
                                viewModel = disassemblyViewModel,
                                attachmentsViewModel = attachmentsViewModel,
                                thumbnails = container.thumbnailLoader,
                                enabled = enabled,
                                onAdd = { openTextSheet(WorkTextKind.NewSection, route.id, "") },
                                onRename = { sectionId, title ->
                                    openTextSheet(WorkTextKind.RenameSection, sectionId, title)
                                },
                                onAddStep = { sectionId ->
                                    openStepSheet(
                                        DisassemblyStepRequest(
                                            token = UUID.randomUUID().toString(),
                                            sectionId = sectionId,
                                        ),
                                    )
                                },
                                onEditStep = { sectionId, step ->
                                    openStepSheet(
                                        DisassemblyStepRequest(
                                            token = UUID.randomUUID().toString(),
                                            sectionId = sectionId,
                                            stepId = step.id,
                                            initialTitle = step.title,
                                            initialNotes = step.notes.orEmpty(),
                                        ),
                                    )
                                },
                                onTakeStepPhoto = { stepId ->
                                    disassemblyViewModel.clearError()
                                    takePhoto(stepId)
                                },
                                onPickStepMedia = { stepId ->
                                    disassemblyViewModel.clearError()
                                    pickFromGallery(stepId)
                                },
                            )
                        },
                    )
                    AttachmentPanels(viewModel = attachmentsViewModel, photos = container.fullPhotoLoader)
                    textRequest?.let { request ->
                        val textViewModel: WorkTextViewModel = viewModel(
                            key = "work-text-${request.token}",
                            factory = WorkTextViewModel.factory(container, request, disassemblyViewModel.writes),
                        )
                        WorkTextSheet(
                            viewModel = textViewModel,
                            kind = request.kind,
                            onDismissRequest = { textRequest = null },
                        )
                    }
                    stepRequest?.let { request ->
                        val stepViewModel: DisassemblyStepViewModel = viewModel(
                            key = "work-step-${request.token}",
                            factory = DisassemblyStepViewModel.factory(
                                container,
                                request,
                                disassemblyViewModel.writes,
                            ),
                        )
                        DisassemblyStepSheet(
                            viewModel = stepViewModel,
                            isEdit = request.isEdit,
                            onDismissRequest = { stepRequest = null },
                        )
                    }
                    workMoveRequest?.let { request ->
                        val moveViewModel: WorkMoveViewModel = viewModel(
                            key = "work-move-${request.token}",
                            factory = WorkMoveViewModel.factory(container, request),
                        )
                        WorkMoveSheet(
                            viewModel = moveViewModel,
                            workTitle = request.title,
                            onDismissRequest = { workMoveRequest = null },
                        )
                    }
                    editRequest?.let { request ->
                        val editViewModel: WorkFormViewModel = viewModel(
                            key = "work-form-${request.token}",
                            factory = WorkFormViewModel.factory(container, state.active, request),
                        )
                        WorkFormSheet(
                            viewModel = editViewModel,
                            usesHours = request.usesHours,
                            onDismissRequest = { editRequest = null },
                            isEdit = request.isEdit,
                            motorcycleName = state.active.name,
                        )
                    }
                }
            }
            composable<RidesRoute> {
                val rideState by rideSession.state.collectAsStateWithLifecycle()
                val rideFinish by rideSession.finish.collectAsStateWithLifecycle()
                // Aligns with the GPS controller every time the tab is shown.
                LaunchedEffect(Unit) { rideSession.sync() }
                // Saved rides, flat folders and favorites (7m): one ViewModel per motorcycle.
                val savedViewModel: SavedRidesViewModel = viewModel(
                    key = "saved-rides-${state.active.id}",
                    factory = SavedRidesViewModel.factory(container, state.active.id),
                )
                val savedState by savedViewModel.state.collectAsStateWithLifecycle()
                // Open folder/favorite panels (null = closed), each with a new token at every opening.
                var nameRequest by rememberSaveable { mutableStateOf<RideNameRequest?>(null) }
                var deleteRequest by rememberSaveable { mutableStateOf<RideDeleteRequest?>(null) }
                RidesScreen(
                    motoName = state.active.name,
                    state = rideState,
                    finishOpen = rideFinish !is RideFinishState.Idle,
                    recoveryPending = recoveryPending,
                    onOpenSelector = { selectorOpen = true },
                    onOpenRecovery = { recoveryDismissed = false },
                    onUpdateOdometerChange = rideSession::setUpdateOdometer,
                    onStart = { rideSession.start(state.active.id) },
                    onLocationDenied = rideSession::onLocationDenied,
                    onStop = rideSession::stop,
                    onDismissMessage = rideSession::dismissMessage,
                    saved = savedState,
                    savedActions = SavedRidesActions(
                        onSelectSection = savedViewModel::selectSection,
                        onOpenFolder = savedViewModel::openFolder,
                        onOpenFavorite = savedViewModel::openFavorite,
                        onClearFilter = savedViewModel::clearFilter,
                        onOpenRide = openRide,
                        onNewFolder = {
                            nameRequest = RideNameRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideNameKind.NewFolder,
                                targetId = state.active.id,
                                initialName = "",
                            )
                        },
                        onRenameFolder = { folder ->
                            nameRequest = RideNameRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideNameKind.RenameFolder,
                                targetId = folder.id,
                                initialName = folder.name,
                            )
                        },
                        onDeleteFolder = { folder ->
                            deleteRequest = RideDeleteRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideDeleteKind.Folder,
                                targetId = folder.id,
                                name = folder.name,
                            )
                        },
                        onRenameFavorite = { favorite ->
                            nameRequest = RideNameRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideNameKind.RenameFavorite,
                                targetId = favorite.id,
                                initialName = favorite.name,
                            )
                        },
                        onDeleteFavorite = { favorite ->
                            deleteRequest = RideDeleteRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideDeleteKind.Favorite,
                                targetId = favorite.id,
                                name = favorite.name,
                            )
                        },
                    ),
                )
                RideFinishDialog(
                    state = rideFinish,
                    onSave = rideSession::save,
                    onDiscard = rideSession::discard,
                    onRetry = rideSession::retry,
                    onLeave = rideSession::leave,
                )
                nameRequest?.let { request ->
                    val nameViewModel: RideNameViewModel = viewModel(
                        key = "ride-name-${request.token}",
                        factory = RideNameViewModel.factory(container, request),
                    )
                    RideNameSheet(
                        viewModel = nameViewModel,
                        kind = request.kind,
                        onDismissRequest = { nameRequest = null },
                    )
                }
                deleteRequest?.let { request ->
                    val deleteViewModel: RideDeleteViewModel = viewModel(
                        key = "ride-delete-${request.token}",
                        factory = RideDeleteViewModel.factory(container, request),
                    )
                    RideDeleteSheet(
                        viewModel = deleteViewModel,
                        request = request,
                        onDismissRequest = { deleteRequest = null },
                        onDeleted = { deleteRequest = null },
                    )
                }
            }
            composable<RideDetailRoute> { entry ->
                val route = entry.toRoute<RideDetailRoute>()
                // The motorcycle the detail was opened for: if another one becomes active, leave.
                val openedFor = rememberSaveable { state.active.id }
                if (openedFor != state.active.id) {
                    LaunchedEffect(Unit) { navController.popBackStack<RideDetailRoute>(inclusive = true) }
                } else {
                    // Scope: this back stack entry.
                    val detailViewModel: RideDetailViewModel = viewModel(
                        key = "ride-detail-$openedFor-${route.id}",
                        factory = RideDetailViewModel.factory(container, openedFor, route.id),
                    )
                    val detailState by detailViewModel.state.collectAsStateWithLifecycle()
                    val mapState by detailViewModel.map.collectAsStateWithLifecycle()
                    val content = detailState as? RideDetailUiState.Content
                    // Open panels (null = closed), each with a new token at every opening.
                    var notesKey by rememberSaveable { mutableStateOf<String?>(null) }
                    var choiceRequest by rememberSaveable { mutableStateOf<RideChoiceRequest?>(null) }
                    var nameRequest by rememberSaveable { mutableStateOf<RideNameRequest?>(null) }
                    var deleteRequest by rememberSaveable { mutableStateOf<RideDeleteRequest?>(null) }
                    RideDetailScreen(
                        state = detailState,
                        map = mapState,
                        onBack = { navController.popBackStack() },
                        onEditNotes = { notesKey = UUID.randomUUID().toString() },
                        onChangeFolder = {
                            choiceRequest = RideChoiceRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideChoiceKind.Folder,
                                rideId = route.id,
                            )
                        },
                        onChangeFavorite = {
                            choiceRequest = RideChoiceRequest(
                                token = UUID.randomUUID().toString(),
                                kind = RideChoiceKind.Favorite,
                                rideId = route.id,
                            )
                        },
                        onDelete = {
                            content?.let { shown ->
                                deleteRequest = RideDeleteRequest(
                                    token = UUID.randomUUID().toString(),
                                    kind = RideDeleteKind.Ride,
                                    targetId = route.id,
                                    readingKept = shown.ride.odometerReadingId != null,
                                )
                            }
                        },
                    )
                    if (content != null) {
                        notesKey?.let { key ->
                            val notesViewModel: RideNotesViewModel = viewModel(
                                key = "ride-notes-${route.id}-$key",
                                factory = RideNotesViewModel.factory(container, route.id, content.ride.notes.orEmpty()),
                            )
                            RideNotesSheet(viewModel = notesViewModel, onDismissRequest = { notesKey = null })
                        }
                        choiceRequest?.let { request ->
                            val choiceViewModel: RideChoiceViewModel = viewModel(
                                key = "ride-choice-${request.token}",
                                factory = RideChoiceViewModel.factory(container, request),
                            )
                            val options = when (request.kind) {
                                RideChoiceKind.Folder -> rideFolderOptions(content.folders, content.ride.rideFolderId)
                                RideChoiceKind.Favorite -> rideFavoriteOptions(
                                    favorites = content.favorites,
                                    currentFavoriteId = content.ride.favoriteRouteId,
                                    noneLabel = stringResource(R.string.ride_choice_favorite_none),
                                )
                            }
                            RideChoiceSheet(
                                viewModel = choiceViewModel,
                                kind = request.kind,
                                options = options,
                                onDismissRequest = { choiceRequest = null },
                                onNewFavorite = {
                                    choiceRequest = null
                                    nameRequest = RideNameRequest(
                                        token = UUID.randomUUID().toString(),
                                        kind = RideNameKind.NewFavorite,
                                        targetId = route.id,
                                        initialName = "",
                                    )
                                },
                            )
                        }
                    }
                    nameRequest?.let { request ->
                        val nameViewModel: RideNameViewModel = viewModel(
                            key = "ride-name-${request.token}",
                            factory = RideNameViewModel.factory(container, request),
                        )
                        RideNameSheet(
                            viewModel = nameViewModel,
                            kind = request.kind,
                            onDismissRequest = { nameRequest = null },
                        )
                    }
                    deleteRequest?.let { request ->
                        val deleteViewModel: RideDeleteViewModel = viewModel(
                            key = "ride-delete-${request.token}",
                            factory = RideDeleteViewModel.factory(container, request),
                        )
                        RideDeleteSheet(
                            viewModel = deleteViewModel,
                            request = request,
                            onDismissRequest = { deleteRequest = null },
                            // By route, so it cannot pop a second screen if the user already went back.
                            onDeleted = {
                                deleteRequest = null
                                navController.popBackStack<RideDetailRoute>(inclusive = true)
                            },
                        )
                    }
                }
            }
            composable<CountersRoute> {
                val countersViewModel: CountersViewModel = viewModel(
                    key = "counters-${state.active.id}-${state.active.usesHours}",
                    factory = CountersViewModel.factory(container, state.active),
                )
                val countersState by countersViewModel.state.collectAsStateWithLifecycle()
                CountersScreen(
                    motorcycle = state.active,
                    state = countersState,
                    onOpenSelector = { selectorOpen = true },
                    onAddReading = openReadingSheet,
                )
            }
            composable<SettingsRoute> {
                val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))
                val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
                val backupState by settingsViewModel.backupState.collectAsStateWithLifecycle()
                // The system picker: it returns null if the user cancels.
                val createBackup = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/zip"),
                ) { uri -> if (uri != null) settingsViewModel.exportBackup(uri.toString()) }
                SettingsScreen(
                    appVersionName = container.appVersionName,
                    themeMode = themeMode,
                    onThemeModeChange = settingsViewModel::setThemeMode,
                    onOpenMotorcycles = { navController.navigate(MotorcyclesRoute) },
                    backupState = backupState,
                    onImportBackup = onImportBackup,
                    onExportBackup = {
                        try {
                            createBackup.launch("pitlane-backup-${container.timeProvider.today()}.zip")
                        } catch (_: ActivityNotFoundException) {
                            settingsViewModel.onBackupPickerUnavailable()
                        }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<MotorcyclesRoute> {
                MotorcyclesScreen(
                    motorcycles = state.motorcycles,
                    activeId = state.active.id,
                    onOpenMotorcycle = { id -> navController.navigate(MotorcycleEditRoute(id)) },
                    onAdd = { navController.navigate(MotorcycleEditRoute()) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<MotorcycleEditRoute> { entry ->
                val route = entry.toRoute<MotorcycleEditRoute>()
                // Default scope: the ViewModel belongs to this back stack entry, so a new motorcycle
                // and the detail of an existing one never share leftover state.
                val formViewModel: MotoFormViewModel = viewModel(
                    factory = MotoFormViewModel.factory(container, route.id),
                )
                MotorcycleEditScreen(
                    viewModel = formViewModel,
                    isEdit = route.id != null,
                    onClose = { navController.popBackStack() },
                    onDelete = {
                        val id = route.id
                        if (id != null) {
                            navController.popBackStack()
                            session.delete(id)
                        }
                    },
                )
            }
        }
    }

    if (selectorOpen) {
        MotoSelectorSheet(
            motorcycles = state.motorcycles,
            activeId = state.active.id,
            onSelect = { id ->
                session.select(id)
                selectorOpen = false
            },
            onAdd = {
                selectorOpen = false
                navController.navigate(MotorcycleEditRoute())
            },
            onDismissRequest = { selectorOpen = false },
        )
    }

    readingSheetKey?.let { sheetKey ->
        // Activity scope + key (moto id and opening token): see readingSheetKey.
        val readingViewModel: ReadingFormViewModel = viewModel(
            key = "reading-${state.active.id}-$sheetKey",
            factory = ReadingFormViewModel.factory(container, state.active),
        )
        NewReadingSheet(
            viewModel = readingViewModel,
            usesHours = state.active.usesHours,
            onDismissRequest = { readingSheetKey = null },
            motorcycleName = state.active.name,
        )
    }

    maintenanceSheetKey?.let { sheetKey ->
        val formViewModel: MaintenanceFormViewModel = viewModel(
            key = "maintenance-form-${state.active.id}-${state.active.usesHours}-$sheetKey",
            factory = MaintenanceFormViewModel.factory(container, state.active),
        )
        MaintenanceFormSheet(
            viewModel = formViewModel,
            usesHours = state.active.usesHours,
            onDismissRequest = { maintenanceSheetKey = null },
        )
    }

    // Recovery of a ride left in `recording` (7l): Save/Discard or Discard only, never Resume. A save in
    // progress shows its review instead of the offer; "Più tardi" closes the offer and goes to the Giri tab.
    if (recoveryFinish !is RideFinishState.Idle) {
        RideFinishDialog(
            state = recoveryFinish,
            onSave = recovery::save,
            onDiscard = recovery::discardFromReview,
            onRetry = recovery::retry,
            onLeave = recovery::leaveReview,
        )
    } else if (recoveryPending && !recoveryDismissed) {
        RideRecoveryDialog(
            state = checkNotNull(recoveryState),
            failed = recoveryFailed,
            onSave = recovery::startSave,
            onDiscard = recovery::discard,
            onLater = {
                recoveryDismissed = true
                navController.navigateToTopLevel(TopLevelDestination.Rides)
            },
        )
    }
}

private fun NavDestination?.isOn(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.route::class) } == true

/** Standard bottom bar behavior: one copy per section, state saved and restored. */
private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
