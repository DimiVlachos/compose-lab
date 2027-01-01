package dev.dimvlachos.lab.sunprintdemo

import dev.dimvlachos.lab.core.presentation.components.sunprint.PrintMessage
import dev.dimvlachos.lab.core.presentation.components.sunprint.PrintPicture

internal object SunPrintContent {
    const val Contact = "June Alder"
    const val Status = "Active 5 min ago"
    const val Initials = "JA"
    const val Date = "Saturday 10:24 AM"
    private const val June = "June"
    private const val You = "You"

    val messages =
        listOf(
            PrintMessage("o1", June, false, "Made it up to Harlow Gorge before the rain"),
            PrintMessage("o2", You, true, "Jealous. Bring me back something green"),
            PrintMessage("fern", June, false, "Pressed fern", PrintPicture.Fern),
            PrintMessage("m3", June, false, "Pressed it in your field guide"),
            PrintMessage(
                "quote",
                You,
                true,
                "It’s beautiful. Keep one small thing from every good day",
            ),
            PrintMessage("wall", June, false, "Okay, that is going on my wall"),
            PrintMessage("m6", You, true, "Same trail next week?"),
        )
}
