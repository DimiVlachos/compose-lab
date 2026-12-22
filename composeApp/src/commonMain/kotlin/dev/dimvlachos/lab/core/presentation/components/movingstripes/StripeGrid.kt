package dev.dimvlachos.lab.core.presentation.components.movingstripes

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val StripeMoments = 4

// The prototype's sizes, in dp.
internal const val StripeSlitDp = .7f
internal const val StripeMomentDp = 22.5f
internal const val StripePeekDp = 74f
internal const val StripeOverhangDp = 11f
internal const val StripeTapeDp = 30f

internal class StripeGrid(
    val widthPx: Int,
    stageHeightPx: Int,
    val density: Float,
    val moments: Int = StripeMoments,
) {
    // The bitmaps are q times smaller than the screen, so a strip is a whole number of device
    // pixels.
    val q: Int = if (density > 2f) ceil(density / 1.5f - .01f).toInt() else 1
    val s: Float = density / q
    val slit: Int = max(1, (StripeSlitDp * s).roundToInt())
    val gear: Int = max(4, (StripeMomentDp * s / slit).roundToInt())

    val momentPx: Int = slit * gear * q

    val cw: Int = (widthPx + q - 1) / q
    val ph: Int = (min(widthPx / density * .64f, stageHeightPx / density * .385f) * s).roundToInt()

    // On the strip grid, as end is, so both stops show a whole moment.
    val home: Int = ((widthPx - StripePeekDp * density) / momentPx).roundToInt() * momentPx

    val length: Int = ceil(widthPx * 2.6f).toInt()

    val end: Int = home - (home - (widthPx - length)).floorDiv(momentPx) * momentPx

    fun strip(x: Int, y: Int): Int = (x + gear * y).floorDiv(gear * slit).mod(moments)

    fun momentAt(x: Int, y: Int): Int = (moments - strip(x, y)) % moments

    // The stage height counts only through ph: a new one that leaves the picture as tall must not
    // weave it again or end a drag.
    override fun equals(other: Any?): Boolean =
        other is StripeGrid &&
            widthPx == other.widthPx &&
            density == other.density &&
            moments == other.moments &&
            ph == other.ph

    override fun hashCode(): Int = ((widthPx * 31 + density.hashCode()) * 31 + moments) * 31 + ph
}
