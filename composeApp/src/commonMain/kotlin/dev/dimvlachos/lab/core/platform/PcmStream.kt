package dev.dimvlachos.lab.core.platform

// Mono samples from -1 to 1 at 44.1 kHz.
internal interface PcmSource {
    fun opened(leadFrames: Int)

    fun render(out: FloatArray, frames: Int)
}
