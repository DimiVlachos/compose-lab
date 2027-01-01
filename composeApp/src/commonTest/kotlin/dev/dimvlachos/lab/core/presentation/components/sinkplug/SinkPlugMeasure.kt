package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer

@OptIn(ExperimentalTestApi::class)
internal fun withMeasurer(block: (TextMeasurer) -> Unit) = runComposeUiTest {
    var measurer: TextMeasurer? = null
    setContent { measurer = rememberTextMeasurer() }
    waitForIdle()
    block(measurer!!)
}
