package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.Composable

// No gyroscope where the tests run.
@Composable
internal actual fun TurnRates(enabled: Boolean, onTurn: (rate: Float, seconds: Float) -> Unit) =
    Unit
