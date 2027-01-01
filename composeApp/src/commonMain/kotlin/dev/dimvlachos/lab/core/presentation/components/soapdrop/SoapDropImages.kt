package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

internal fun isWidePicture(width: Float, height: Float) = height < width * .5f

internal fun pictureHorizon(wide: Boolean) = if (wide) .72f else .545f

internal fun soapCrop(
    imageWidth: Int,
    imageHeight: Int,
    width: Float,
    height: Float,
    horizon: Float,
): SoapCrop {
    val shape = height / width
    val full = imageHeight.toFloat() / imageWidth
    return if (shape <= full) {
        val tall = imageWidth * shape
        SoapCrop(0f, horizon * (imageHeight - tall), imageWidth.toFloat(), tall)
    } else {
        val across = imageHeight / shape
        SoapCrop((imageWidth - across) / 2f, 0f, across, imageHeight.toFloat())
    }
}

internal suspend fun readSoapPicture(wide: Boolean): ImageBitmap =
    Res.readBytes("files/soapdrop/lake-${if (wide) "wide" else "tall"}.jpg").decodeToImageBitmap()

// Sent to the GPU now, not on the frame that first draws it.
internal suspend fun loadSoapPicture(wide: Boolean): ImageBitmap =
    withContext(Dispatchers.Default) { readSoapPicture(wide).also { it.prepareToDraw() } }

internal class SoapPictures(
    val load: suspend (wide: Boolean) -> ImageBitmap = ::loadSoapPicture,
) {
    var tall by mutableStateOf<ImageBitmap?>(null)
    var wide by mutableStateOf<ImageBitmap?>(null)

    fun of(wide: Boolean) = if (wide) this.wide else tall

    fun keep(wide: Boolean, picture: ImageBitmap) {
        if (wide) this.wide = picture else tall = picture
    }
}

// The pictures outlast the Watch that starts the demo over: the new one takes them before the old
// one lets go.
private object KeptPictures {
    class Run(val pictures: SoapPictures, val number: Int)

    private var kept: SoapPictures? = null
    private var runs = 0

    fun take(): Run = Run(kept ?: SoapPictures().also { kept = it }, ++runs)

    fun release(run: Run) {
        if (run.number == runs) kept = null
    }
}

@Composable
internal fun rememberSoapPictures(): SoapPictures {
    val run = remember { KeptPictures.take() }
    DisposableEffect(run) { onDispose { KeptPictures.release(run) } }
    return run.pictures
}
