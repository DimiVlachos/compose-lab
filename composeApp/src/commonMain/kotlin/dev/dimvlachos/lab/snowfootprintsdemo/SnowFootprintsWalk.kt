package dev.dimvlachos.lab.snowfootprintsdemo

import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFriend
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowTownNames

internal object SnowFootprintsWalk {
    val friend = SnowFriend(name = "Ben Whitaker", firstName = "Ben")
    val names =
        SnowTownNames(
            streets = listOf("MAPLE ST", "ELM ST", "MILL RD", "COURT ST", "LIBRARY LN"),
            green = "Town Green",
        )
}
