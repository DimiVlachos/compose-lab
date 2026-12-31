package dev.dimvlachos.lab.core.presentation.components.sunprint

internal val TestStage = SunPrintStage(427f, 760f)

internal val TestMessages =
    listOf(
        PrintMessage("o1", "June", false, "Made it up to Harlow Gorge before the rain"),
        PrintMessage("o2", "You", true, "Jealous. Bring me back something green"),
        PrintMessage("fern", "June", false, "Pressed fern", PrintPicture.Fern),
        PrintMessage("m3", "June", false, "Pressed it in your field guide"),
        PrintMessage("quote", "You", true, "It’s beautiful. Keep one small thing"),
        PrintMessage("wall", "June", false, "Okay, that is going on my wall"),
        PrintMessage("m6", "You", true, "Same trail next week?"),
    )

internal val TestLabel = BlockSize(150f, 22f)

// The sizes the chat measures at the default font on a 427 dp wide phone.
internal val TestSizes =
    listOf(
        BlockSize(220f, 59f),
        BlockSize(175f, 59f),
        BlockSize(0f, 0f),
        BlockSize(223f, 38.5f),
        BlockSize(229f, 59f),
        BlockSize(234f, 38.5f),
        BlockSize(182f, 38.5f),
    )

internal fun testState(stage: SunPrintStage = TestStage): SunPrintState =
    SunPrintState(TestMessages).apply { layout(stage, TestLabel, TestSizes) }

internal fun SunPrintState.item(id: String): SunPrintItem = items.first { it.message.id == id }

internal fun SunPrintState.run(seconds: Float, eachStep: () -> Unit = {}) {
    var left = seconds
    while (left > 1e-4f) {
        step(1f / 120f)
        eachStep()
        left -= 1f / 120f
    }
}

internal fun SunPrintState.pick(vararg ids: String) {
    openPicker()
    ids.forEach { toggle(item(it)) }
}

internal fun SunPrintState.drag(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    ms: Long = 400L,
    lift: Boolean = true,
    eachStep: () -> Unit = {},
) {
    var t = 10_000L
    down(x0, y0, t)
    val moves = 24
    for (i in 1..moves) {
        t += ms / moves
        move(x0 + (x1 - x0) * i / moves, y0 + (y1 - y0) * i / moves, t)
        run(ms / 1000f / moves, eachStep)
    }
    if (lift) up(x1, y1, t + 200L)
}

internal fun SunPrintState.printed(vararg ids: String = arrayOf("fern", "quote", "wall")) {
    pick(*ids)
    main()
    run(3f)
    main()
    run(4f)
    main()
    run(6f)
}
