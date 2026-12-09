package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice

/** Rules for the maintenances closed with a work that is then deleted. */
object ReopeningRules {
    /**
     * Periodicity of the reopened maintenance. It becomes active again only if it was suspended by
     * that closure and is still suspended. In every other case it is none: not periodic, kept (the
     * periodicity lives on the renewal, which is not touched), or already removed or reactivated.
     */
    fun periodicityAfter(choice: PeriodicityChoice, current: Periodicity): Periodicity =
        if (choice == PeriodicityChoice.Suspended && current == Periodicity.Suspended) {
            Periodicity.Active
        } else {
            Periodicity.None
        }
}
