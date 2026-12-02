package it.marcocalbucci.pitlane.domain.service

import java.util.UUID

/** Generates the textual UUID used as `id` on every table. */
interface IdGenerator {
    fun newId(): String
}

class RandomUuidGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
