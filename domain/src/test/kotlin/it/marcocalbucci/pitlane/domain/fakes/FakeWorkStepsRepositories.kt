package it.marcocalbucci.pitlane.domain.fakes

import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.SectionWithSteps
import it.marcocalbucci.pitlane.domain.repository.AttachmentRepository
import it.marcocalbucci.pitlane.domain.repository.ChecklistRepository
import it.marcocalbucci.pitlane.domain.repository.DisassemblyRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

fun testChecklistItem(
    id: String,
    workId: String,
    position: Int,
    text: String = "Voce $id",
    isDone: Boolean = false,
): ChecklistItem = ChecklistItem(id = id, workId = workId, text = text, isDone = isDone, position = position)

fun testSection(
    id: String,
    workId: String,
    position: Int,
    title: String = "Sezione $id",
): DisassemblySection = DisassemblySection(id = id, workId = workId, title = title, position = position)

fun testStep(
    id: String,
    sectionId: String,
    position: Int,
    title: String = "Passo $id",
    notes: String? = null,
): DisassemblyStep = DisassemblyStep(id = id, sectionId = sectionId, title = title, notes = notes, position = position)

fun testAttachment(
    id: String,
    owner: AttachmentOwner,
    position: Int,
    motorcycleId: String = "moto-1",
    kind: AttachmentKind = AttachmentKind.Photo,
): Attachment = Attachment(
    id = id,
    motorcycleId = motorcycleId,
    owner = owner,
    kind = kind,
    fileName = if (kind == AttachmentKind.Photo) "$id.jpg" else "$id.mp4",
    mimeType = if (kind == AttachmentKind.Photo) "image/jpeg" else "video/mp4",
    sizeBytes = 1_000L,
    width = null,
    height = null,
    durationS = null,
    position = position,
    createdAt = TEST_NOW,
)

private val ChecklistOrder = compareBy<ChecklistItem>({ it.position }, { it.id })
private val SectionOrder = compareBy<DisassemblySection>({ it.position }, { it.id })
private val StepOrder = compareBy<DisassemblyStep>({ it.position }, { it.id })
private val AttachmentOrder = compareBy<Attachment>({ it.position }, { it.id })

/** True when [ordered] holds exactly the ids of [live], each once. */
private fun sameIds(live: List<String>, ordered: List<String>): Boolean =
    ordered.size == live.size && ordered.toSet() == live.toSet()

/** Position = index in [orderedIds] for the rows listed there; the others are untouched. */
private fun <T> List<T>.withPositions(orderedIds: List<String>, id: (T) -> String, copy: (T, Int) -> T): List<T> =
    map { row ->
        val index = orderedIds.indexOf(id(row))
        if (index >= 0) copy(row, index) else row
    }

/**
 * In-memory checklist. Deleted items are removed. [isWorkLive] tells whether a work can still get
 * items; [rejectWrites] makes every conditional write return false.
 */
class FakeChecklistRepository(
    initial: List<ChecklistItem> = emptyList(),
    private val isWorkLive: (String) -> Boolean = { true },
) : ChecklistRepository {
    private val items = MutableStateFlow(initial)

    val all: List<ChecklistItem> get() = items.value

    /** One entry per write that was applied, like "insert:c1". */
    val writes = mutableListOf<String>()

    var rejectWrites = false

    private fun ofWork(workId: String) = items.value.filter { it.workId == workId }.sortedWith(ChecklistOrder)

    override fun observeByWork(workId: String): Flow<List<ChecklistItem>> =
        items.map { list -> list.filter { it.workId == workId }.sortedWith(ChecklistOrder) }

    override suspend fun listByWork(workId: String): List<ChecklistItem> = ofWork(workId)

    override suspend fun find(id: String): ChecklistItem? = items.value.firstOrNull { it.id == id }

    override suspend fun insert(item: ChecklistItem, now: Instant): Boolean {
        if (rejectWrites || !isWorkLive(item.workId)) return false
        writes.add("insert:${item.id}")
        items.value = items.value + item
        return true
    }

    override suspend fun updateText(id: String, text: String, now: Instant): Boolean =
        change(id, "text") { it.copy(text = text) }

    override suspend fun setDone(id: String, isDone: Boolean, now: Instant): Boolean =
        change(id, "done") { it.copy(isDone = isDone) }

    override suspend fun softDelete(id: String, now: Instant): Boolean {
        val item = find(id)
        if (rejectWrites || item == null) return false
        writes.add("delete:$id")
        items.value = items.value.filterNot { it.id == id }
        assign(ofWork(item.workId).map { it.id })
        return true
    }

    override suspend fun reorder(workId: String, orderedIds: List<String>, now: Instant): Boolean {
        if (rejectWrites || !sameIds(ofWork(workId).map { it.id }, orderedIds)) return false
        writes.add("reorder:$workId")
        assign(orderedIds)
        return true
    }

    private fun assign(orderedIds: List<String>) {
        items.value = items.value.withPositions(orderedIds, { it.id }) { item, position -> item.copy(position = position) }
    }

    private fun change(id: String, label: String, transform: (ChecklistItem) -> ChecklistItem): Boolean {
        if (rejectWrites || items.value.none { it.id == id }) return false
        writes.add("$label:$id")
        items.value = items.value.map { if (it.id == id) transform(it) else it }
        return true
    }
}

/**
 * In-memory attachments. Deleted attachments are removed. [isOwnerLive] tells whether an owner can
 * still get attachments; [rejectWrites] makes every conditional write return false. [workOfStep]
 * gives the work of a live step, for [observeByWork] (steps are grouped by id, not by position).
 */
class FakeAttachmentRepository(
    initial: List<Attachment> = emptyList(),
    private val isOwnerLive: (AttachmentOwner) -> Boolean = { true },
    private val workOfStep: (String) -> String? = { null },
) : AttachmentRepository {
    private val attachments = MutableStateFlow(initial)

    val all: List<Attachment> get() = attachments.value

    /** One entry per write that was applied, like "insert:a1". */
    val writes = mutableListOf<String>()

    var rejectWrites = false

    private fun ofOwner(owner: AttachmentOwner) =
        attachments.value.filter { it.owner == owner }.sortedWith(AttachmentOrder)

    override fun observeByOwner(owner: AttachmentOwner): Flow<List<Attachment>> =
        attachments.map { list -> list.filter { it.owner == owner }.sortedWith(AttachmentOrder) }

    override suspend fun listByOwner(owner: AttachmentOwner): List<Attachment> = ofOwner(owner)

    override fun observeByWork(workId: String): Flow<List<Attachment>> = attachments.map { list ->
        list.filter { attachment ->
            when (val owner = attachment.owner) {
                is AttachmentOwner.OfWork -> owner.workId == workId
                is AttachmentOwner.OfStep -> workOfStep(owner.stepId) == workId
            }
        }.sortedWith(
            compareBy<Attachment>(
                { it.owner is AttachmentOwner.OfStep },
                { (it.owner as? AttachmentOwner.OfStep)?.stepId.orEmpty() },
            ).then(AttachmentOrder),
        )
    }

    override suspend fun find(id: String): Attachment? = attachments.value.firstOrNull { it.id == id }

    override suspend fun insert(attachment: Attachment, now: Instant): Boolean {
        if (rejectWrites || !isOwnerLive(attachment.owner)) return false
        writes.add("insert:${attachment.id}")
        attachments.value = attachments.value + attachment
        return true
    }

    override suspend fun softDelete(id: String, now: Instant): Boolean {
        val attachment = find(id)
        if (rejectWrites || attachment == null) return false
        writes.add("delete:$id")
        attachments.value = attachments.value.filterNot { it.id == id }
        val orderedIds = ofOwner(attachment.owner).map { it.id }
        attachments.value = attachments.value.withPositions(orderedIds, { it.id }) { row, position ->
            row.copy(position = position)
        }
        return true
    }

    /** Cascade of [FakeDisassemblyRepository]: removes the attachments of a step. Not logged in [writes]. */
    fun removeByStep(stepId: String) {
        attachments.value = attachments.value.filterNot { it.owner == AttachmentOwner.OfStep(stepId) }
    }
}

/**
 * In-memory sections and steps. Deleted rows are removed; deleting a section or a step also
 * removes the attachments of its steps from [attachments], if given. [rejectWrites] makes every
 * conditional write return false.
 */
class FakeDisassemblyRepository(
    initialSections: List<DisassemblySection> = emptyList(),
    initialSteps: List<DisassemblyStep> = emptyList(),
    private val attachments: FakeAttachmentRepository? = null,
    private val isWorkLive: (String) -> Boolean = { true },
) : DisassemblyRepository {
    private val sections = MutableStateFlow(initialSections)
    private val steps = MutableStateFlow(initialSteps)

    val allSections: List<DisassemblySection> get() = sections.value
    val allSteps: List<DisassemblyStep> get() = steps.value

    /** One entry per write that was applied, like "insertSection:s1". */
    val writes = mutableListOf<String>()

    var rejectWrites = false

    private fun sectionsOf(workId: String) = sections.value.filter { it.workId == workId }.sortedWith(SectionOrder)

    private fun stepsOf(sectionId: String) = steps.value.filter { it.sectionId == sectionId }.sortedWith(StepOrder)

    override fun observeByWork(workId: String): Flow<List<SectionWithSteps>> =
        combine(sections, steps) { sectionList, stepList ->
            sectionList.filter { it.workId == workId }.sortedWith(SectionOrder).map { section ->
                SectionWithSteps(section, stepList.filter { it.sectionId == section.id }.sortedWith(StepOrder))
            }
        }

    override suspend fun findSection(id: String): DisassemblySection? = sections.value.firstOrNull { it.id == id }

    override suspend fun findStep(id: String): DisassemblyStep? = steps.value.firstOrNull { it.id == id }

    override suspend fun listSections(workId: String): List<DisassemblySection> = sectionsOf(workId)

    override suspend fun listSteps(sectionId: String): List<DisassemblyStep> = stepsOf(sectionId)

    override suspend fun insertSection(section: DisassemblySection, now: Instant): Boolean {
        if (rejectWrites || !isWorkLive(section.workId)) return false
        writes.add("insertSection:${section.id}")
        sections.value = sections.value + section
        return true
    }

    override suspend fun renameSection(id: String, title: String, now: Instant): Boolean {
        if (rejectWrites || findSection(id) == null) return false
        writes.add("renameSection:$id")
        sections.value = sections.value.map { if (it.id == id) it.copy(title = title) else it }
        return true
    }

    override suspend fun softDeleteSection(id: String, now: Instant): Boolean {
        val section = findSection(id)
        if (rejectWrites || section == null) return false
        writes.add("deleteSection:$id")
        val removedSteps = stepsOf(id).map { it.id }
        steps.value = steps.value.filterNot { it.sectionId == id }
        removedSteps.forEach { attachments?.removeByStep(it) }
        sections.value = sections.value.filterNot { it.id == id }
        assignSections(sectionsOf(section.workId).map { it.id })
        return true
    }

    override suspend fun reorderSections(workId: String, orderedIds: List<String>, now: Instant): Boolean {
        if (rejectWrites || !sameIds(sectionsOf(workId).map { it.id }, orderedIds)) return false
        writes.add("reorderSections:$workId")
        assignSections(orderedIds)
        return true
    }

    override suspend fun insertStep(step: DisassemblyStep, now: Instant): Boolean {
        if (rejectWrites || findSection(step.sectionId) == null) return false
        writes.add("insertStep:${step.id}")
        steps.value = steps.value + step
        return true
    }

    override suspend fun updateStep(id: String, title: String, notes: String?, now: Instant): Boolean {
        if (rejectWrites || findStep(id) == null) return false
        writes.add("updateStep:$id")
        steps.value = steps.value.map { if (it.id == id) it.copy(title = title, notes = notes) else it }
        return true
    }

    override suspend fun softDeleteStep(id: String, now: Instant): Boolean {
        val step = findStep(id)
        if (rejectWrites || step == null) return false
        writes.add("deleteStep:$id")
        steps.value = steps.value.filterNot { it.id == id }
        attachments?.removeByStep(id)
        assignSteps(stepsOf(step.sectionId).map { it.id })
        return true
    }

    override suspend fun reorderSteps(sectionId: String, orderedIds: List<String>, now: Instant): Boolean {
        if (rejectWrites || !sameIds(stepsOf(sectionId).map { it.id }, orderedIds)) return false
        writes.add("reorderSteps:$sectionId")
        assignSteps(orderedIds)
        return true
    }

    private fun assignSections(orderedIds: List<String>) {
        sections.value = sections.value.withPositions(orderedIds, { it.id }) { row, position ->
            row.copy(position = position)
        }
    }

    private fun assignSteps(orderedIds: List<String>) {
        steps.value = steps.value.withPositions(orderedIds, { it.id }) { row, position ->
            row.copy(position = position)
        }
    }
}
