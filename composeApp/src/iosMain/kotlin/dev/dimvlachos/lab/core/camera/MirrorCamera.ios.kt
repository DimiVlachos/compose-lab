package dev.dimvlachos.lab.core.camera

import androidx.compose.runtime.Composable

// No camera on iOS yet: the mirror shows its still reflection.
@Composable
internal actual fun rememberCameraAccess(enabled: Boolean, facing: CameraFacing): CameraAccess =
    CameraAccess.Unavailable
