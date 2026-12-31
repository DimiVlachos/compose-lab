package dev.dimvlachos.lab.coldbreathdemo

import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathEpisode
import dev.dimvlachos.lab.core.presentation.components.coldbreath.ColdBreathNext

// An invented show, and the episodes that follow the one playing.
internal object ColdBreathContent {
    val Episode =
        ColdBreathEpisode(
            title = "First Snow",
            subtitle = "Porch Light, episode 4",
            upNextTitle = "Up next",
            upNext =
                listOf(
                    ColdBreathNext("The Sugarhouse", "Episode 5, 24 min"),
                    ColdBreathNext("Mud Season", "Episode 6, 22 min"),
                    ColdBreathNext("Town Meeting Day", "Episode 7, 26 min"),
                    ColdBreathNext("Black Ice", "Episode 8, 23 min"),
                ),
        )
}
