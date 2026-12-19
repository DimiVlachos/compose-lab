package dev.dimvlachos.lab.core.presentation

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

// A UI test that steps a long script frame by frame takes 5–10 s on a laptop and about seven times
// that on a CI runner since Compose 1.13, past the test runner's own 60 s.
internal val SlowUiTest: Duration = 3.minutes
