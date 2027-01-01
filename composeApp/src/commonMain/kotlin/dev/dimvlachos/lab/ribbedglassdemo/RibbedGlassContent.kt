package dev.dimvlachos.lab.ribbedglassdemo

import dev.dimvlachos.lab.core.presentation.components.ribbedglass.GlassPhoto
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.ribbedglass_place_aurora
import dev.dimvlachos.lab.resources.ribbedglass_place_balloons
import dev.dimvlachos.lab.resources.ribbedglass_place_beach
import dev.dimvlachos.lab.resources.ribbedglass_place_canyon
import dev.dimvlachos.lab.resources.ribbedglass_place_citrus
import dev.dimvlachos.lab.resources.ribbedglass_place_lake
import dev.dimvlachos.lab.resources.ribbedglass_place_pool
import dev.dimvlachos.lab.resources.ribbedglass_place_rain
import dev.dimvlachos.lab.resources.ribbedglass_place_tulips
import dev.dimvlachos.lab.resources.ribbedglass_title_aurora
import dev.dimvlachos.lab.resources.ribbedglass_title_balloons
import dev.dimvlachos.lab.resources.ribbedglass_title_beach
import dev.dimvlachos.lab.resources.ribbedglass_title_canyon
import dev.dimvlachos.lab.resources.ribbedglass_title_citrus
import dev.dimvlachos.lab.resources.ribbedglass_title_lake
import dev.dimvlachos.lab.resources.ribbedglass_title_pool
import dev.dimvlachos.lab.resources.ribbedglass_title_rain
import dev.dimvlachos.lab.resources.ribbedglass_title_tulips

internal object RibbedGlassContent {
    // In the order the component decodes the pictures.
    val photos =
        listOf(
            GlassPhoto(
                Res.string.ribbedglass_title_citrus,
                "Rosa Delgado",
                Res.string.ribbedglass_place_citrus,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_tulips,
                "Hannah Whitlock",
                Res.string.ribbedglass_place_tulips,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_pool,
                "Priya Raman",
                Res.string.ribbedglass_place_pool,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_balloons,
                "Marcus Bell",
                Res.string.ribbedglass_place_balloons,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_beach,
                "Theo Lind",
                Res.string.ribbedglass_place_beach,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_canyon,
                "Sam Okafor",
                Res.string.ribbedglass_place_canyon,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_rain,
                "Dana Brooks",
                Res.string.ribbedglass_place_rain,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_lake,
                "June Alder",
                Res.string.ribbedglass_place_lake,
            ),
            GlassPhoto(
                Res.string.ribbedglass_title_aurora,
                "June Alder",
                Res.string.ribbedglass_place_aurora,
            ),
        )
}
