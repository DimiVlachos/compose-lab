package dev.dimvlachos.lab.geodedemo

import dev.dimvlachos.lab.core.presentation.components.geode.GeodeAlbum
import dev.dimvlachos.lab.core.presentation.components.geode.GeodePhoto

internal object GeodeContent {
    const val Pebble = "Creek bed"

    // The place of "Biscuit in the red canoe" among the photos.
    const val Canoe = 8

    val albums =
        listOf(
                "Saturday hikes" to 214,
                "Biscuit" to 388,
                "Nana's garden" to 96,
                "Road trips" to 152,
                "Sunday kitchen" to 71,
            )
            .mapIndexed { i, (name, count) ->
                GeodeAlbum(name, count, "files/geode/album_$i.webp")
            }

    val photos =
        listOf(
                "South Rim, Arizona" to "October 4",
                "The porch on Alder Street" to "June 21",
                "June's eighth birthday" to "March 9",
                "Golden Gate, first light" to "May 17",
                "Low tide, Outer Banks" to "July 28",
                "Route 100, Vermont" to "October 12",
                "Camp at Bluebird Lake" to "August 15",
                "Balloon morning, Albuquerque" to "October 6",
                "Biscuit in the red canoe" to "September 1",
                "Nana's peach pie" to "August 24",
            )
            .mapIndexed { i, (name, date) -> GeodePhoto(name, date, "files/geode/photo_$i.webp") }
}
