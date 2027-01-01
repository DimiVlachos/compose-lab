package dev.dimvlachos.lab.core.presentation.components.bedsheet

import kotlin.math.roundToInt

internal val TallPlace =
    SheetPlace(width = 411f, height = 811f, cuff = 62f, open = 349f, shut = 721f)
internal val NarrowPlace =
    SheetPlace(width = 360f, height = 690f, cuff = 62f, open = 228f, shut = 600f)
internal val WidePlace =
    SheetPlace(width = 640f, height = 270f, cuff = 62f, open = 40f, shut = 180f)

internal class Finger(val sheet: BedsheetState, val hz: Int = 60) {
    var time = 0L
        private set

    var x = 226f
    var y = 0f
        private set

    private val frame
        get() = 1f / hz

    fun run(seconds: Float) {
        repeat((seconds * hz).roundToInt()) {
            time += (1000f / hz).toLong()
            sheet.advance(frame)
        }
    }

    fun down(at: Float = sheet.hemSeen + 30f) {
        y = at
        sheet.down(x, y, time)
    }

    fun move(to: Float, millis: Int) {
        val from = y
        val steps = maxOf(1, (millis * hz / 1000f).roundToInt())
        val start = time
        for (i in 1..steps) {
            sheet.advance(frame)
            time = start + millis.toLong() * i / steps
            y = from + (to - from) * i / steps
            sheet.move(x, y, time)
        }
    }

    fun up(): SheetRelease = sheet.up(time)

    fun cancel() = sheet.cancel(time)

    fun flick(length: Float = -190f, millis: Int = 130) {
        down()
        run(.05f)
        move(y + length, millis)
        up()
    }
}

internal fun sheetAt(place: SheetPlace = TallPlace, reducedMotion: Boolean = false): BedsheetState =
    BedsheetState(reducedMotion).also { it.place(place) }

internal fun BedsheetCloth.billow(): Float {
    var most = 0f
    for (i in 0 until count) most = maxOf(most, z[i] - fold[i])
    return most
}
