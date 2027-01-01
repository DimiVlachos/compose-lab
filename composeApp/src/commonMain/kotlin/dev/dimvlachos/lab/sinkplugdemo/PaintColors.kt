package dev.dimvlachos.lab.sinkplugdemo

import androidx.compose.ui.graphics.Color
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugSwatches

internal class PaintColor(val name: String, val code: Int, val swatch: Color)

// Invented paints, the prototype's.
internal object PaintColors {
    private val names =
        listOf(
            "Sea Glass",
            "Clay Pot",
            "Sea Glass Pale",
            "Night Ferry",
            "Butter Dish",
            "Sea Glass Deep",
            "Porch Swing",
            "Plum Jam",
            "Smoked Sea Glass",
            "Maple Street",
            "Fog Signal",
            "Garden Gate",
            "Peach Crate",
            "Sea Oats",
            "Barn Door",
            "Linen Closet",
            "Deep Sea",
            "Lilac Hour",
        )

    val all = names.mapIndexed { i, name ->
        PaintColor(name, 1100 + i * 37 % 800, SinkPlugSwatches[i])
    }

    private val words = names.map { it.lowercase().split(' ') }

    private val spaces = Regex("\\s+")

    // The places in [all] of the colors in which every word of [query] begins a word of the name.
    fun matching(query: String): List<Int> {
        val asked = query.lowercase().split(spaces).filter { it.isNotEmpty() }
        return all.indices.filter { i ->
            asked.all { word -> words[i].any { it.startsWith(word) } }
        }
    }
}
