package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

internal class PageScene {
    val page = FoldedPage()
    val lights = Lights()
    val holes = arrayOfNulls<PunchedHole>(January2027.Cells)
    val dots = ArrayList<PaperDot>()
    var f = 0f
    var foldSet = FoldSet.Weekly
    val marks = FoldSet.Weekly.marks.copyOf()
    var ironed = 0f
    var lamp = 1f
    var ringWeek = 1
    var ringDay = 2
    var ringDrawn = 1f
    var toolX = 0f
    var toolY = 0f
    var toolShown = 0f
    var toolDown = 0f
    var rubX = 0f
    var rubShown = 0f
    var printShown = 1f

    fun refold(stage: CalendarStage) {
        page.fold(stage, f, foldSet)
        lights.find(page, holes)
    }
}
