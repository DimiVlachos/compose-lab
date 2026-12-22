package dev.dimvlachos.lab.core.platform.speech

import androidx.compose.runtime.Composable

@Composable internal actual fun rememberSpeechRenderer(): SpeechRenderer = NoSpeechRenderer

private object NoSpeechRenderer : SpeechRenderer {
    override suspend fun render(sentences: List<String>): List<SpokenSentence>? = null

    override fun close() = Unit
}
