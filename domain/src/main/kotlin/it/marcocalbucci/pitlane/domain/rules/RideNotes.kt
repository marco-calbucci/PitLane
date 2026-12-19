package it.marcocalbucci.pitlane.domain.rules

object RideNotes {
    /**
     * Trims the notes; blank or null notes become null. Line breaks inside the text are kept.
     * There is no length limit.
     */
    fun normalize(notes: String?): String? {
        val trimmed = notes?.trim()
        return if (trimmed.isNullOrEmpty()) null else trimmed
    }
}
