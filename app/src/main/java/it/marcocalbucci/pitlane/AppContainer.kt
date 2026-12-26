package it.marcocalbucci.pitlane

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import it.marcocalbucci.pitlane.attachments.AttachmentImporter
import it.marcocalbucci.pitlane.attachments.CameraCapture
import it.marcocalbucci.pitlane.attachments.FullPhotoLoader
import it.marcocalbucci.pitlane.attachments.ThumbnailLoader
import it.marcocalbucci.pitlane.attachments.VideoOpener
import it.marcocalbucci.pitlane.backup.AndroidBackupDestination
import it.marcocalbucci.pitlane.backup.BackupExportController
import it.marcocalbucci.pitlane.backup.BackupImportController
import it.marcocalbucci.pitlane.data.PitlaneData
import it.marcocalbucci.pitlane.data.purge.PurgeResult
import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.model.SystemFolderNames
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.RandomUuidGenerator
import it.marcocalbucci.pitlane.domain.service.SystemTimeProvider
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import it.marcocalbucci.pitlane.domain.usecase.AddAttachment
import it.marcocalbucci.pitlane.domain.usecase.AddChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.AddSection
import it.marcocalbucci.pitlane.domain.usecase.AddStep
import it.marcocalbucci.pitlane.domain.usecase.AppendRidePoints
import it.marcocalbucci.pitlane.domain.usecase.ArchiveWork
import it.marcocalbucci.pitlane.domain.usecase.CheckClosure
import it.marcocalbucci.pitlane.domain.usecase.CheckNewReading
import it.marcocalbucci.pitlane.domain.usecase.CheckNewWork
import it.marcocalbucci.pitlane.domain.usecase.CheckRideRecovery
import it.marcocalbucci.pitlane.domain.usecase.CheckWorkDeletion
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenance
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenanceWithWork
import it.marcocalbucci.pitlane.domain.usecase.CountOpenHoursDue
import it.marcocalbucci.pitlane.domain.usecase.CreateFavoriteFromRide
import it.marcocalbucci.pitlane.domain.usecase.CreateFolder
import it.marcocalbucci.pitlane.domain.usecase.CreateMaintenance
import it.marcocalbucci.pitlane.domain.usecase.CreateMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.CreateRideFolder
import it.marcocalbucci.pitlane.domain.usecase.CreateWork
import it.marcocalbucci.pitlane.domain.usecase.DeleteAttachment
import it.marcocalbucci.pitlane.domain.usecase.DeleteChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.DeleteFavoriteRoute
import it.marcocalbucci.pitlane.domain.usecase.DeleteFolder
import it.marcocalbucci.pitlane.domain.usecase.DeleteMaintenance
import it.marcocalbucci.pitlane.domain.usecase.DeleteMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.DeleteRide
import it.marcocalbucci.pitlane.domain.usecase.DeleteRideFolder
import it.marcocalbucci.pitlane.domain.usecase.DeleteSection
import it.marcocalbucci.pitlane.domain.usecase.DeleteStep
import it.marcocalbucci.pitlane.domain.usecase.DeleteWork
import it.marcocalbucci.pitlane.domain.usecase.DiscardRideRecording
import it.marcocalbucci.pitlane.domain.usecase.FinishRideRecording
import it.marcocalbucci.pitlane.domain.usecase.MoveChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.MoveFolder
import it.marcocalbucci.pitlane.domain.usecase.MoveRideToFolder
import it.marcocalbucci.pitlane.domain.usecase.MoveSection
import it.marcocalbucci.pitlane.domain.usecase.MoveStep
import it.marcocalbucci.pitlane.domain.usecase.MoveWork
import it.marcocalbucci.pitlane.domain.usecase.ObserveActiveMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.ObserveArchivedWorks
import it.marcocalbucci.pitlane.domain.usecase.ObserveAttachments
import it.marcocalbucci.pitlane.domain.usecase.ObserveChecklist
import it.marcocalbucci.pitlane.domain.usecase.ObserveDisassembly
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderContent
import it.marcocalbucci.pitlane.domain.usecase.ObserveFolderTree
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenanceDetail
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenanceHistory
import it.marcocalbucci.pitlane.domain.usecase.ObserveMaintenances
import it.marcocalbucci.pitlane.domain.usecase.ObserveMotorcycles
import it.marcocalbucci.pitlane.domain.usecase.ObserveOdometer
import it.marcocalbucci.pitlane.domain.usecase.ObserveWorkAttachments
import it.marcocalbucci.pitlane.domain.usecase.ObserveWorkDetail
import it.marcocalbucci.pitlane.domain.usecase.PrepareRideFinish
import it.marcocalbucci.pitlane.domain.usecase.ReactivateMaintenance
import it.marcocalbucci.pitlane.domain.usecase.RenameFavoriteRoute
import it.marcocalbucci.pitlane.domain.usecase.RenameFolder
import it.marcocalbucci.pitlane.domain.usecase.RenameRideFolder
import it.marcocalbucci.pitlane.domain.usecase.RenameSection
import it.marcocalbucci.pitlane.domain.usecase.RestoreWork
import it.marcocalbucci.pitlane.domain.usecase.SaveReading
import it.marcocalbucci.pitlane.domain.usecase.SearchWorks
import it.marcocalbucci.pitlane.domain.usecase.SetActiveMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.SetChecklistItemDone
import it.marcocalbucci.pitlane.domain.usecase.SetRideFavorite
import it.marcocalbucci.pitlane.domain.usecase.SetWorkStatus
import it.marcocalbucci.pitlane.domain.usecase.StartRideRecording
import it.marcocalbucci.pitlane.domain.usecase.UpdateChecklistItem
import it.marcocalbucci.pitlane.domain.usecase.UpdateMaintenance
import it.marcocalbucci.pitlane.domain.usecase.UpdateMotorcycle
import it.marcocalbucci.pitlane.domain.usecase.UpdateRideNotes
import it.marcocalbucci.pitlane.domain.usecase.UpdateStep
import it.marcocalbucci.pitlane.domain.usecase.UpdateWork
import it.marcocalbucci.pitlane.gps.AndroidGpsServiceLauncher
import it.marcocalbucci.pitlane.gps.DeleteMotorcycleWithGpsStop
import it.marcocalbucci.pitlane.gps.RidePointWriter
import it.marcocalbucci.pitlane.gps.RideRecordingController
import it.marcocalbucci.pitlane.recovery.RecoverRecordingRide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * Manual dependency wiring (stack-v1.md): one instance, created by [PitlaneApplication].
 * `:data` is reached only through [PitlaneData], which hands out `:domain` interfaces; the screens
 * get the use cases from here.
 */
class AppContainer(context: Context, applicationScope: CoroutineScope) {

    private val appContext: Context = context.applicationContext

    /** App version read from the package: it is written only in app/build.gradle.kts. */
    @Suppress("DEPRECATION")
    val appVersionName: String =
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()

    private val data = PitlaneData(appContext)

    /** "Today" for the screens (default date of a reading, age of the data): same clock as the use cases. */
    val timeProvider: TimeProvider = SystemTimeProvider()
    private val idGenerator: IdGenerator = RandomUuidGenerator()

    val localPreferences: LocalPreferences get() = data.localPreferences

    /** Export of the backup: it lives here so it goes on when the user leaves Settings. */
    val backupExportController = BackupExportController(
        // In the lambda, so the database is not opened while the container is built.
        export = { output, appVersion -> data.backupExporter.export(output, appVersion) },
        destination = AndroidBackupDestination(appContext),
        appVersion = appVersionName,
        scope = applicationScope,
    )

    /** Physical purge of the trash; the database is opened here if nothing has used it yet. */
    suspend fun purgeTrash(): PurgeResult = data.trashPurger.purge(timeProvider.now())

    /** Names of the two system folders created with every motorcycle (user-facing text lives here). */
    val systemFolderNames = SystemFolderNames(
        maintenance = appContext.getString(R.string.folder_system_maintenance),
        rides = appContext.getString(R.string.folder_system_rides),
    )

    /** Import of a backup by replacement: preview first, then the confirmed write. */
    val backupImportController = BackupImportController(
        preview = { input, activeId -> data.backupImporter.preview(input, activeId) },
        replace = { input, activeId -> data.backupImporter.replace(input, activeId, systemFolderNames) },
        openInput = { uri -> appContext.contentResolver.openInputStream(Uri.parse(uri)) },
        scope = applicationScope,
    )

    val observeMotorcycles = ObserveMotorcycles(data.motorcycleRepository)
    val observeActiveMotorcycle = ObserveActiveMotorcycle(data.motorcycleRepository, data.localPreferences)
    val setActiveMotorcycle = SetActiveMotorcycle(data.motorcycleRepository, data.localPreferences)
    val createMotorcycle = CreateMotorcycle(data.motorcycleRepository, data.localPreferences, idGenerator, timeProvider)
    val updateMotorcycle = UpdateMotorcycle(data.motorcycleRepository, timeProvider)
    private val deleteMotorcycleCascade = DeleteMotorcycle(data.motorcycleRepository, data.localPreferences, timeProvider)

    val observeOdometer = ObserveOdometer(data.odometerRepository, timeProvider)
    val checkNewReading = CheckNewReading(data.motorcycleRepository, data.odometerRepository, timeProvider)
    val saveReading = SaveReading(data.motorcycleRepository, data.odometerRepository, idGenerator, timeProvider)

    val observeMaintenances = ObserveMaintenances(data.maintenanceRepository, data.odometerRepository, timeProvider)
    val observeMaintenanceDetail = ObserveMaintenanceDetail(data.maintenanceRepository, data.odometerRepository, timeProvider)
    val createMaintenance = CreateMaintenance(data.motorcycleRepository, data.maintenanceRepository, idGenerator, timeProvider)
    val updateMaintenance = UpdateMaintenance(data.motorcycleRepository, data.maintenanceRepository, idGenerator, timeProvider)
    val deleteMaintenance = DeleteMaintenance(data.maintenanceRepository, timeProvider)
    val countOpenHoursDue = CountOpenHoursDue(data.maintenanceRepository)
    val checkClosure = CheckClosure(data.motorcycleRepository, data.maintenanceRepository, data.odometerRepository, timeProvider)
    val closeMaintenance = CloseMaintenance(checkClosure, data.maintenanceRepository, idGenerator, timeProvider)
    val closeMaintenanceWithWork = CloseMaintenanceWithWork(
        checkClosure,
        data.maintenanceRepository,
        data.folderRepository,
        idGenerator,
        timeProvider,
    )
    val reactivateMaintenance = ReactivateMaintenance(
        data.motorcycleRepository,
        data.maintenanceRepository,
        data.odometerRepository,
        idGenerator,
        timeProvider,
    )
    val observeMaintenanceHistory = ObserveMaintenanceHistory(data.maintenanceRepository)

    val observeFolderContent = ObserveFolderContent(data.folderRepository, data.workRepository)
    val createFolder = CreateFolder(data.motorcycleRepository, data.folderRepository, idGenerator, timeProvider)
    val renameFolder = RenameFolder(data.folderRepository, timeProvider)
    val deleteFolder = DeleteFolder(data.folderRepository, data.workRepository, timeProvider)
    val observeFolderTree = ObserveFolderTree(data.folderRepository)
    val moveFolder = MoveFolder(data.folderRepository, timeProvider)

    val checkNewWork = CheckNewWork(data.motorcycleRepository, data.folderRepository, data.odometerRepository, timeProvider)
    val createWork = CreateWork(checkNewWork, data.workRepository, idGenerator, timeProvider)
    val observeWorkDetail = ObserveWorkDetail(data.folderRepository, data.workRepository)
    val observeArchivedWorks = ObserveArchivedWorks(data.workRepository)
    val searchWorks = SearchWorks(data.workSearchRepository, data.folderRepository)
    val updateWork = UpdateWork(data.motorcycleRepository, data.workRepository, idGenerator, timeProvider)
    val setWorkStatus = SetWorkStatus(data.workRepository, timeProvider)
    val moveWork = MoveWork(data.workRepository, data.folderRepository, timeProvider)
    val archiveWork = ArchiveWork(data.workRepository, timeProvider)
    val restoreWork = RestoreWork(data.workRepository, timeProvider)
    val checkWorkDeletion = CheckWorkDeletion(data.workRepository, data.maintenanceRepository)
    val deleteWork = DeleteWork(checkWorkDeletion, data.workRepository, timeProvider)

    val observeChecklist = ObserveChecklist(data.checklistRepository)
    val addChecklistItem = AddChecklistItem(data.workRepository, data.checklistRepository, idGenerator, timeProvider)
    val updateChecklistItem = UpdateChecklistItem(data.checklistRepository, timeProvider)
    val setChecklistItemDone = SetChecklistItemDone(data.checklistRepository, timeProvider)
    val deleteChecklistItem = DeleteChecklistItem(data.checklistRepository, timeProvider)
    val moveChecklistItem = MoveChecklistItem(data.checklistRepository, timeProvider)

    val observeDisassembly = ObserveDisassembly(data.disassemblyRepository)
    val addSection = AddSection(data.workRepository, data.disassemblyRepository, idGenerator, timeProvider)
    val renameSection = RenameSection(data.disassemblyRepository, timeProvider)
    val deleteSection = DeleteSection(data.disassemblyRepository, timeProvider)
    val moveSection = MoveSection(data.disassemblyRepository, timeProvider)
    val addStep = AddStep(data.disassemblyRepository, idGenerator, timeProvider)
    val updateStep = UpdateStep(data.disassemblyRepository, timeProvider)
    val deleteStep = DeleteStep(data.disassemblyRepository, timeProvider)
    val moveStep = MoveStep(data.disassemblyRepository, timeProvider)

    val observeAttachments = ObserveAttachments(data.attachmentRepository)
    val observeWorkAttachments = ObserveWorkAttachments(data.attachmentRepository)
    val addAttachment = AddAttachment(
        data.workRepository,
        data.disassemblyRepository,
        data.attachmentRepository,
        idGenerator,
        timeProvider,
    )
    val deleteAttachment = DeleteAttachment(data.attachmentRepository, timeProvider)
    val attachmentImporter = AttachmentImporter(
        appContext,
        applicationScope,
        data.attachmentFileStore,
        data.photoProcessor,
        data.videoMetadataReader,
        addAttachment,
    )
    val cameraCapture = CameraCapture(appContext)
    val thumbnailLoader = ThumbnailLoader(data.attachmentFileStore)
    val fullPhotoLoader = FullPhotoLoader(data.attachmentFileStore)
    val videoOpener = VideoOpener(appContext, data.attachmentFileStore)

    /** Only the wiring needed to compile (7i-0): the screens and the GPS service come in later steps. */
    val finishRideRecording = FinishRideRecording(
        data.motorcycleRepository,
        data.rideRepository,
        data.odometerRepository,
        timeProvider,
    )

    private val appendRidePoints = AppendRidePoints(data.rideRepository)

    /**
     * The GPS recording (7i): the only writer of the points of the ride in progress. Call
     * `rideRecordingController.stopAndFlush()` before `finishRideRecording` (7l).
     */
    val rideRecordingController = RideRecordingController(
        writer = RidePointWriter { rideId, points -> appendRidePoints(rideId, points) },
        launcher = AndroidGpsServiceLauncher(appContext),
        elapsedRealtimeMs = SystemClock::elapsedRealtime,
    )

    /** Starts a ride (7l): inserts it as `recording`; the GPS session is started by `rideRecordingController.begin`. */
    val startRideRecording = StartRideRecording(
        data.motorcycleRepository,
        data.rideFolderRepository,
        data.favoriteRouteRepository,
        data.rideRepository,
        idGenerator,
        timeProvider,
    )

    /**
     * The ride in `recording`, if any (7l). The screens use it to find the ride the GPS service is
     * following when their ViewModel was created after the ride started (the controller only knows
     * whether it is recording, not which ride).
     */
    suspend fun findRecordingRide(): RecordingRide? = data.rideRepository.findRecording()

    private val checkRideRecovery = CheckRideRecovery(data.motorcycleRepository, data.rideRepository)

    /** Summary and odometer proposal of a ride about to be saved (7l). Writes nothing. */
    val prepareRideFinish = PrepareRideFinish(
        data.motorcycleRepository,
        data.rideRepository,
        data.odometerRepository,
        idGenerator,
        timeProvider,
    )

    /** Physical discard of the ride in `recording` and its points (7l). */
    val discardRideRecording = DiscardRideRecording(data.rideRepository)

    /**
     * Recovery of a ride left in `recording` (7k): Save/Discard or Discard only, never Resume. While the
     * GPS service is recording here ([RideRecordingController.isRecording]) there is nothing to recover.
     */
    val recoverRecordingRide = RecoverRecordingRide(
        checkRecovery = checkRideRecovery,
        prepareFinish = prepareRideFinish,
        finishRecording = finishRideRecording,
        discardRecording = discardRideRecording,
        isRecordingHere = { rideRecordingController.isRecording },
    )

    // --- 7m: saved rides, ride folders, favorites and ride detail ---
    // :domain has no "observe" use case for these lists: the screens read the repositories' flows
    // through the read-only functions below (the repositories themselves stay private to the container).

    /** Saved rides of the motorcycle, newest first. */
    fun observeSavedRides(motorcycleId: String): Flow<List<SavedRide>> =
        data.rideRepository.observeSaved(motorcycleId)

    /** Live ride folders of the motorcycle (flat; the system one "Senza cartella" included). */
    fun observeRideFolders(motorcycleId: String): Flow<List<RideFolder>> =
        data.rideFolderRepository.observeAll(motorcycleId)

    /** Live favorite routes (global: they belong to no motorcycle). */
    fun observeFavoriteRoutes(): Flow<List<FavoriteRoute>> = data.favoriteRouteRepository.observeAll()

    /** Not archived works of the motorcycle still to do or in progress (read-only, for the Home). */
    fun observePendingWorks(motorcycleId: String): Flow<List<Work>> =
        data.workRepository.observePending(motorcycleId)

    /** Reference ride of a favorite (derived: first saved ride by start, then id), or null. */
    suspend fun findReferenceRide(favoriteRouteId: String): SavedRide? =
        data.rideRepository.findReferenceRide(favoriteRouteId)

    /** Every GPS point of a ride, ordered by `seq` (7n): read-only, for the map of the ride detail. */
    suspend fun listRidePoints(rideId: String): List<RidePoint> = data.rideRepository.listPoints(rideId)

    val createRideFolder = CreateRideFolder(data.motorcycleRepository, data.rideFolderRepository, idGenerator, timeProvider)
    val renameRideFolder = RenameRideFolder(data.rideFolderRepository, timeProvider)
    val deleteRideFolder = DeleteRideFolder(data.rideFolderRepository, data.rideRepository, timeProvider)

    val createFavoriteFromRide = CreateFavoriteFromRide(
        data.rideRepository,
        data.favoriteRouteRepository,
        idGenerator,
        timeProvider,
    )
    val renameFavoriteRoute = RenameFavoriteRoute(data.favoriteRouteRepository, timeProvider)
    val deleteFavoriteRoute = DeleteFavoriteRoute(data.favoriteRouteRepository, data.rideRepository, timeProvider)

    val updateRideNotes = UpdateRideNotes(data.rideRepository, timeProvider)
    val moveRideToFolder = MoveRideToFolder(data.rideRepository, data.rideFolderRepository, timeProvider)
    val setRideFavorite = SetRideFavorite(data.rideRepository, data.favoriteRouteRepository, timeProvider)
    val deleteRide = DeleteRide(data.rideRepository, timeProvider)

    /** Deletion of a motorcycle (7k): stops its GPS session first, the cascade discards the ride. */
    val deleteMotorcycle = DeleteMotorcycleWithGpsStop(
        stopIfRecordingFor = { motorcycleId -> rideRecordingController.stopIfRecordingFor(motorcycleId) },
        deleteMotorcycle = { motorcycleId -> deleteMotorcycleCascade(motorcycleId) },
    )
}
