package it.marcocalbucci.pitlane.domain.fakes

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.model.MotorcycleDetails
import it.marcocalbucci.pitlane.domain.model.NewMotorcycle
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.ThemeMode
import it.marcocalbucci.pitlane.domain.repository.LocalPreferences
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/** Test doubles shared by the :domain suites. Nothing here is used by production code. */

val TEST_TODAY: LocalDate = LocalDate.of(2026, 12, 1)
val TEST_NOW: Instant = Instant.parse("2026-12-01T10:00:00Z")

class FixedTimeProvider(
    var instant: Instant = TEST_NOW,
    var date: LocalDate = TEST_TODAY,
) : TimeProvider {
    override fun now(): Instant = instant
    override fun today(): LocalDate = date
}

/** Returns "id-1", "id-2", ... */
class SequentialIdGenerator(private val prefix: String = "id") : IdGenerator {
    private var counter = 0

    override fun newId(): String {
        counter += 1
        return "$prefix-$counter"
    }
}

class FakeLocalPreferences(
    activeId: String? = null,
    theme: ThemeMode = ThemeMode.System,
) : LocalPreferences {
    private val active = MutableStateFlow(activeId)
    private val themeState = MutableStateFlow(theme)

    override val activeMotorcycleId: StateFlow<String?> = active.asStateFlow()
    override val themeMode: StateFlow<ThemeMode> = themeState.asStateFlow()

    override fun setActiveMotorcycleId(id: String?) {
        active.value = id
    }

    override fun setThemeMode(mode: ThemeMode) {
        themeState.value = mode
    }
}

fun testMotorcycle(
    id: String = "moto-1",
    name: String = "Aprilia RS 125",
    usesHours: Boolean = false,
): Motorcycle = Motorcycle(
    id = id,
    name = name,
    brand = null,
    model = null,
    plate = null,
    year = null,
    usesHours = usesHours,
)

fun testReading(
    id: String,
    date: LocalDate,
    kmM: Long,
    hoursS: Long? = null,
    motorcycleId: String = "moto-1",
    createdAt: Instant = TEST_NOW,
    source: ReadingSource = ReadingSource.Manual,
    notes: String? = null,
): OdometerReading = OdometerReading(
    id = id,
    motorcycleId = motorcycleId,
    readingDate = date,
    kmM = kmM,
    hoursS = hoursS,
    notes = notes,
    source = source,
    createdAt = createdAt,
)

class FakeMotorcycleRepository(initial: List<Motorcycle> = emptyList()) : MotorcycleRepository {
    private val motorcycles = MutableStateFlow(initial)

    val created = mutableListOf<NewMotorcycle>()
    val updates = mutableListOf<Triple<String, MotorcycleDetails, Instant>>()
    val deletions = mutableListOf<Pair<String, Instant>>()

    override fun observeAll(): Flow<List<Motorcycle>> = motorcycles

    override suspend fun listAll(): List<Motorcycle> = motorcycles.value

    override suspend fun find(id: String): Motorcycle? = motorcycles.value.firstOrNull { it.id == id }

    override suspend fun createWithSystemFolders(newMotorcycle: NewMotorcycle) {
        created.add(newMotorcycle)
        val d = newMotorcycle.details
        motorcycles.value = motorcycles.value +
            Motorcycle(newMotorcycle.id, d.name, d.brand, d.model, d.plate, d.year, d.usesHours)
    }

    override suspend fun update(id: String, details: MotorcycleDetails, now: Instant) {
        updates.add(Triple(id, details, now))
        motorcycles.value = motorcycles.value.map {
            if (it.id == id) {
                it.copy(
                    name = details.name,
                    brand = details.brand,
                    model = details.model,
                    plate = details.plate,
                    year = details.year,
                    usesHours = details.usesHours,
                )
            } else {
                it
            }
        }
    }

    override suspend fun softDeleteCascade(id: String, now: Instant) {
        deletions.add(id to now)
        motorcycles.value = motorcycles.value.filterNot { it.id == id }
    }
}

class FakeOdometerRepository(initial: List<OdometerReading> = emptyList()) : OdometerRepository {
    private val readings = MutableStateFlow(initial)

    /** Live readings of every motorcycle, in insertion order. */
    val all: List<OdometerReading> get() = readings.value

    /** Ids of the readings replaced by [overwriteDate]. */
    val replacedIds = mutableListOf<String>()

    override fun observeHistory(motorcycleId: String): Flow<List<OdometerReading>> =
        readings.map { list ->
            list.filter { it.motorcycleId == motorcycleId }.sortedWith(OdometerReading.OfficialOrder)
        }

    override fun observeCurrent(motorcycleId: String): Flow<CurrentReadings> =
        observeHistory(motorcycleId).map { CurrentReadings.from(it) }

    override suspend fun history(motorcycleId: String): List<OdometerReading> =
        readings.value.filter { it.motorcycleId == motorcycleId }.sortedWith(OdometerReading.OfficialOrder)

    override suspend fun insert(reading: OdometerReading) {
        readings.value = readings.value + reading
    }

    override suspend fun overwriteDate(reading: OdometerReading) {
        val replaced = readings.value.filter {
            it.motorcycleId == reading.motorcycleId && it.readingDate == reading.readingDate
        }
        replacedIds.addAll(replaced.map { it.id })
        readings.value = readings.value.filterNot { it in replaced } + reading
    }
}
