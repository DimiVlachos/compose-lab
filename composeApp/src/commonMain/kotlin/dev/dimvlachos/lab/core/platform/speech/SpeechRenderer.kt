package dev.dimvlachos.lab.core.platform.speech

import androidx.compose.runtime.Composable

internal interface SpeechRenderer {
    // Null when the phone has no usable voice. Cancelling the call stops the engine.
    suspend fun render(sentences: List<String>): List<SpokenSentence>?

    // Lets the engine go. A later render starts a new one.
    fun close()
}

@Composable internal expect fun rememberSpeechRenderer(): SpeechRenderer
