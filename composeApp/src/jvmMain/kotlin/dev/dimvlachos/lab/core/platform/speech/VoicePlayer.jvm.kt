package dev.dimvlachos.lab.core.platform.speech

import androidx.compose.runtime.Composable

@Composable internal actual fun rememberVoicePlayer(voice: VoicePcm): VoicePlayer = NoVoicePlayer

@Composable internal actual fun rememberVoiceFocus(): VoiceFocus = NoVoiceFocus

private object NoVoicePlayer : VoicePlayer {
    override val position: Float? = null

    override val stamped = false

    override fun play(from: Float) = Unit

    override fun pause() = Unit

    override fun setVolume(v: Float) = Unit

    override fun release() = Unit

    override fun watchHeadphones(on: Boolean) = Unit

    override var onInterrupted: () -> Unit
        get() = {}
        set(_) = Unit
}

private object NoVoiceFocus : VoiceFocus {
    override fun request(): Boolean = false

    override fun release() = Unit

    override var onLost: (Boolean) -> Unit
        get() = {}
        set(_) = Unit
}
