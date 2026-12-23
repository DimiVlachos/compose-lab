package dev.dimvlachos.lab.core.camera

import androidx.compose.runtime.Composable

internal enum class CameraFacing {
    Front,
    Back,
}

/** A camera's live picture: the front one shown as a mirror, the back one as it sees. */
internal interface MirrorCamera {
    /**
     * Shows the camera in [mirror] until cancelled, which stops it but keeps its last frame, so a
     * pause never flashes something else. Throws if the camera cannot work at all. When it drops
     * out for a moment, the front camera stops [showing] until it is back; the back one keeps its
     * last frame and says so in [droppedOut].
     */
    suspend fun run()

    /** The camera's latest frame, upright. Paints nothing while not [showing]. */
    val mirror: MirrorFramePainter

    /** Whether [mirror] has a frame to show. */
    val showing: Boolean

    val droppedOut: Boolean

    // Only once [run] has ended: a running camera's next frame would bring the picture back.
    fun forget()

    // Android's Recents keeps a picture of the screen, which must not hold a camera frame.
    fun keepOutOfRecents(keep: Boolean)
}

/** Whether this demo may use the camera, and what can be done if not. */
internal sealed interface CameraAccess {
    /** No camera to ask for: not on this platform, no such camera, or not while recording. */
    data object Unavailable : CameraAccess

    class Granted(val camera: MirrorCamera) : CameraAccess

    /**
     * Not granted, and the system will still ask the user when [ask] is called. A refusal in its
     * dialog hands over a new [Askable], so a demo can tell the answer has come.
     */
    class Askable(val ask: () -> Unit) : CameraAccess

    /** Refused for good: the system will not ask again, only [openSettings] can turn it on. */
    class Blocked(val openSettings: () -> Unit) : CameraAccess
}

/**
 * Where the camera [facing] this way stands for this app; it never asks by itself. Disabled, it is
 * always [CameraAccess.Unavailable].
 */
@Composable
internal expect fun rememberCameraAccess(
    enabled: Boolean,
    facing: CameraFacing = CameraFacing.Front,
): CameraAccess
