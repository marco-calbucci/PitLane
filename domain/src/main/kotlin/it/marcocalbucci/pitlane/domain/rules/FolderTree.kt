package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.Folder

enum class DestinationError { NotFound, OtherMotorcycle, SystemFolder, Cycle }

object FolderRules {
    /**
     * Checks a folder chosen as the container of a new or moved folder or work. The system folder
     * is never a direct destination; its subfolders are normal folders. The root is not a
     * [Folder]: the caller decides whether it is allowed (folders yes, works no).
     */
    fun destinationError(motorcycleId: String, destination: Folder?): DestinationError? = when {
        destination == null -> DestinationError.NotFound
        destination.motorcycleId != motorcycleId -> DestinationError.OtherMotorcycle
        destination.isSystem -> DestinationError.SystemFolder
        else -> null
    }
}

/**
 * Read-only view of the live folders of one motorcycle. Every walk remembers the visited folders,
 * so a cycle already present in the data (for example from an import) never loops forever.
 */
class FolderTree(folders: List<Folder>) {
    private val byId = folders.associateBy { it.id }
    private val byParent = folders.groupBy { it.parentId }

    fun find(folderId: String): Folder? = byId[folderId]

    /** Direct subfolders in [Folder.Order]; a null [parentId] gives the root folders. */
    fun children(parentId: String?): List<Folder> = byParent[parentId].orEmpty().sortedWith(Folder.Order)

    /** From the root to [folderId], both included. Empty if the folder is unknown. */
    fun path(folderId: String): List<Folder> {
        val visited = HashSet<String>()
        val chain = ArrayList<Folder>()
        var current = byId[folderId]
        while (current != null && visited.add(current.id)) {
            chain.add(current)
            current = current.parentId?.let { byId[it] }
        }
        return chain.asReversed()
    }

    /** Ids of every folder below [folderId], itself excluded. */
    fun descendantIds(folderId: String): Set<String> {
        val visited = linkedSetOf(folderId)
        val pending = ArrayDeque(listOf(folderId))
        while (pending.isNotEmpty()) {
            val id = pending.removeFirst()
            byParent[id].orEmpty().forEach { if (visited.add(it.id)) pending.add(it.id) }
        }
        return visited - folderId
    }

    /** True if moving [folderId] inside [destinationId] would create a cycle. */
    fun createsCycle(folderId: String, destinationId: String): Boolean =
        destinationId == folderId || destinationId in descendantIds(folderId)
}
