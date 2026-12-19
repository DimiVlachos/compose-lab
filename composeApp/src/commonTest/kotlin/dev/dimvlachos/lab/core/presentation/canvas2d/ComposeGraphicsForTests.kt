package dev.dimvlachos.lab.core.presentation.canvas2d

// Compose 1.13 registers its Skia graphics only when a UI starts, so a test that draws into a
// bitmap on its own registers them first.
internal expect fun registerComposeGraphics()
