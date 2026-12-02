package it.marcocalbucci.pitlane.domain.service

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Source of "now" and "today", injected so that domain logic is deterministic in tests. */
interface TimeProvider {
    fun now(): Instant

    /** Calendar date in the device time zone (used for `reading_date`). */
    fun today(): LocalDate
}

class SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Instant.now()
    override fun today(): LocalDate = LocalDate.now(ZoneId.systemDefault())
}
