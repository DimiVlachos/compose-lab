package dev.dimvlachos.lab.core.presentation.components.treering

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertTrue

class TreeRingWoodTest {
    private val months =
        List(24) { MonthRing(2025 + it / 12, it % 12 + 1, 20 + it * 7, 1, Color.Gray) }

    @Test
    fun aShortStagesSliceHasItsWood() {
        val s = TreeRingState(months)
        s.layout(300f, 320f, chatTop = 62f, chatH = 203f)
        val wood = buildTreeRingWood(s.slice!!, months, density = 2f, dark = false)
        assertTrue(wood.size > 0 && wood.shadowSize > wood.size)
    }

    @Test
    fun aSliceWithNoRoomBuildsNoNegativeSurface() {
        val slice = SliceGeometry.of(0f, 0f, -5f, IntArray(months.size) { months[it].count })
        val wood = buildTreeRingWood(slice, months, density = 2f, dark = true)
        assertTrue(wood.size > 0 && wood.shadowSize > 0)
    }
}
