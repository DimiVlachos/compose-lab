package dev.dimvlachos.lab.core.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Range
import android.util.Size
import androidx.activity.compose.LocalActivity
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.permission.PermissionStatus
import dev.dimvlachos.lab.core.permission.rememberPermissionStatus
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred

@Composable
internal actual fun rememberCameraAccess(enabled: Boolean, facing: CameraFacing): CameraAccess {
    if (!enabled) return CameraAccess.Unavailable
    val context = LocalContext.current
    val hasCamera =
        remember(facing) {
            context.packageManager.hasSystemFeature(
                when (facing) {
                    CameraFacing.Front -> PackageManager.FEATURE_CAMERA_FRONT
                    CameraFacing.Back -> PackageManager.FEATURE_CAMERA
                },
            )
        }
    if (!hasCamera) return CameraAccess.Unavailable
    val status = rememberPermissionStatus(Manifest.permission.CAMERA)
    val activity = LocalActivity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val grantedAccess =
        remember(context, lifecycleOwner, facing) {
            CameraAccess.Granted(
                AndroidMirrorCamera(context, activity, lifecycleOwner, facing),
            )
        }
    // Remembered per status, so each refusal still hands the demo a new Askable.
    return remember(status, grantedAccess) {
        when (status) {
            PermissionStatus.Granted -> grantedAccess
            is PermissionStatus.Askable -> CameraAccess.Askable(status.ask)
            is PermissionStatus.Blocked -> CameraAccess.Blocked(status.openSettings)
        }
    }
}

// About 720p: sharp enough behind the fog, light enough to blur every frame.
private val AnalysisSize = Size(1280, 720)

private val log = Logger.withTag("MirrorCamera")

/**
 * The camera through CameraX's image analysis rather than a preview surface: the fog draws the
 * mirror twice, sharp and blurred, and the pinhole room turns and blurs its picture, so each frame
 * has to be an image they can paint.
 */
private class AndroidMirrorCamera(
    private val context: Context,
    private val activity: Activity?,
    private val lifecycleOwner: LifecycleOwner,
    private val facing: CameraFacing,
) : MirrorCamera {
    private val painter =
        when (facing) {
            CameraFacing.Front -> MirrorFramePainter()
            CameraFacing.Back -> MirrorFramePainter(mirrored = false)
        }
    private val selector =
        when (facing) {
            CameraFacing.Front -> CameraSelector.DEFAULT_FRONT_CAMERA
            CameraFacing.Back -> CameraSelector.DEFAULT_BACK_CAMERA
        }
    private val dropout = CameraDropout()

    // The dim-room brightening, kept across pauses: back from one, the picture carries on as
    // bright as it was rather than starting dark again. The back camera has none: a viewfinder
    // shows what the lens sees, and brightening a dark room would mostly show noise.
    private val gain = if (facing == CameraFacing.Front) CameraGain() else null

    override val mirror: MirrorFramePainter = painter

    override val showing: Boolean
        get() = painter.hasFrame

    override val droppedOut: Boolean
        get() = dropout.isOut

    override fun forget() = painter.show(null)

    override fun keepOutOfRecents(keep: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        activity?.setRecentsScreenshotEnabled(!keep)
    }

    // Only called once CAMERA is granted, on the main thread.
    @OptIn(ExperimentalCamera2Interop::class)
    override suspend fun run() {
        val provider = ProcessCameraProvider.awaitInstance(context)
        check(provider.hasCamera(selector)) { "no ${facing.name.lowercase()} camera" }
        val display = checkNotNull(context.display) { "no display to face" }
        val builder =
            ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                AnalysisSize,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                            ),
                        )
                        .build(),
                )
                .setTargetRotation(display.rotation)
        // A front camera's small sensor sees little in a dim bathroom: let it expose each frame
        // for longer, down to the slowest frame rate it offers, rather than stay dark. A back
        // camera is moved about, which so long an exposure would smear.
        if (facing == CameraFacing.Front) {
            slowestFrameRates(provider)?.let {
                Camera2Interop.Extender(builder)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
            }
        }
        val analysis = builder.build()
        val executor = Executors.newSingleThreadExecutor()
        // You, found in each of the mirror's frames, so the room behind you can be the bathroom's.
        val cutter = if (facing == CameraFacing.Front) PersonCutter() else null
        val ring = FrameRing(gain, cutter)
        // Closed once the camera stops, so a frame still on its way cannot show after it.
        val gate = FrameGate(painter)
        var first = true
        analysis.setAnalyzer(executor) { image ->
            image.use {
                if (gate.closed) return@use
                // Before the copy, so a frame from before a dropout cannot pass for the camera's
                // return.
                val mark = dropout.mark()
                val frame = ring.next(it)
                if (first) {
                    first = false
                    log.i { "first frame ${frame.width}x${frame.height}" }
                }
                if (gate.offer(frame)) dropout.recovered(mark)
            }
        }

        // The activity turns itself, so the frames' rotation follows the display by hand.
        val displays = context.getSystemService(DisplayManager::class.java)
        val rotation =
            object : DisplayManager.DisplayListener {
                override fun onDisplayChanged(displayId: Int) {
                    if (displayId == display.displayId) analysis.targetRotation = display.rotation
                }

                override fun onDisplayAdded(displayId: Int) {}

                override fun onDisplayRemoved(displayId: Int) {}
            }
        displays.registerDisplayListener(rotation, null)

        // A camera taken by another app for a moment only hides the mirror until it is back, or
        // leaves the back camera's last frame to fade out; one the system has disabled, or broken,
        // ends it for this visit.
        val failure = CompletableDeferred<Unit>()
        val cameraState =
            Observer<CameraState> { state ->
                val error = state.error ?: return@Observer
                if (error.type == CameraState.ErrorType.CRITICAL) {
                    failure.completeExceptionally(
                        IllegalStateException("camera error ${error.code}"),
                    )
                } else {
                    log.w { "the camera dropped out (${error.code}), waiting for it" }
                    when (facing) {
                        CameraFacing.Front -> painter.show(null)
                        CameraFacing.Back -> dropout.lost()
                    }
                }
            }
        val camera =
            try {
                provider.bindToLifecycle(lifecycleOwner, selector, analysis)
            } catch (e: Exception) {
                displays.unregisterDisplayListener(rotation)
                executor.execute { cutter?.close() }
                executor.shutdown()
                throw e
            }
        camera.cameraInfo.cameraState.observe(lifecycleOwner, cameraState)
        try {
            failure.await()
        } finally {
            gate.close()
            camera.cameraInfo.cameraState.removeObserver(cameraState)
            provider.unbind(analysis)
            analysis.clearAnalyzer()
            displays.unregisterDisplayListener(rotation)
            // The last frame stays, until it is forgotten: back from a pause, the face waits for
            // the camera, not a still.
            // On the camera's thread, after any frame still being cut.
            executor.execute { cutter?.close() }
            executor.shutdown()
        }
    }
}

// The slowest frame rates the front camera offers that still reach 24 a second in good light.
@OptIn(ExperimentalCamera2Interop::class)
private fun slowestFrameRates(provider: ProcessCameraProvider): Range<Int>? =
    Camera2CameraInfo.from(provider.getCameraInfo(CameraSelector.DEFAULT_FRONT_CAMERA))
        .getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        ?.filter { it.upper >= 24 }
        ?.minByOrNull { it.lower }

/** The brightening a dim room needs, eased from frame to frame. */
private class CameraGain {
    @Volatile var value = 1f
}

/**
 * Three bitmaps the camera's frames are copied into in turn, so no frame allocates one: one on
 * screen, one being drawn, one being filled. Never recycled, as the last may still be on screen.
 * With a [gain] each is brightened, and with a [cutter] each comes with the mask of the person in
 * it.
 */
private class FrameRing(private val gain: CameraGain?, private val cutter: PersonCutter?) {
    private val bitmaps = arrayOfNulls<Bitmap>(3)
    private var index = 0
    private var scratch: ByteBuffer? = null

    fun next(image: ImageProxy): CameraFrame {
        val plane = image.planes[0]
        // Rows may be padded: the bitmap is as wide as a padded row, the frame says what is used.
        val rowPixels = plane.rowStride / plane.pixelStride
        index = (index + 1) % bitmaps.size
        val bitmap =
            bitmaps[index]?.takeIf { it.width == rowPixels && it.height == image.height }
                ?: Bitmap.createBitmap(rowPixels, image.height, Bitmap.Config.ARGB_8888).also {
                    bitmaps[index] = it
                }
        val buffer = plane.buffer.apply { rewind() }
        gain?.let {
            it.value =
                autoGain(
                    it.value,
                    meanBrightness(buffer, plane.rowStride, image.width, image.height),
                )
        }
        if (buffer.remaining() >= bitmap.byteCount) {
            bitmap.copyPixelsFromBuffer(buffer)
        } else {
            // The last row can stop short of its padding: copy into a buffer a full bitmap long.
            val full =
                scratch?.takeIf { it.capacity() == bitmap.byteCount }
                    ?: ByteBuffer.allocateDirect(bitmap.byteCount).also { scratch = it }
            full.clear()
            full.put(buffer)
            full.rewind()
            bitmap.copyPixelsFromBuffer(full)
        }
        val rotation = image.imageInfo.rotationDegrees
        val brightened = gain?.value ?: 1f
        return CameraFrame(
            bitmap.asImageBitmap(),
            width = image.width,
            height = image.height,
            rotationDegrees = rotation,
            gain = brightened,
            mask = cutter?.cut(bitmap, image.width, image.height, rotation, brightened),
        )
    }

    // The frame's average brightness, 0 to 1, from a sparse grid of its RGBA pixels.
    private fun meanBrightness(buffer: ByteBuffer, rowStride: Int, width: Int, height: Int): Float {
        var sum = 0
        var count = 0
        for (gy in 1..BrightnessGrid) {
            val row = height * gy / (BrightnessGrid + 1) * rowStride
            for (gx in 1..BrightnessGrid) {
                val at = row + width * gx / (BrightnessGrid + 1) * 4
                for (channel in 0..2) sum += buffer.get(at + channel).toInt() and 0xff
                count += 3
            }
        }
        return sum / (count * 255f)
    }
}

private const val BrightnessGrid = 8
