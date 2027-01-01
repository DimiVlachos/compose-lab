package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap

internal enum class GlassShot(private val file: String) {
    Citrus("citrus"),
    Tulips("tulips"),
    Pool("pool"),
    Balloons("balloons"),
    Beach("beach"),
    Canyon("canyon"),
    Rain("rain"),
    Lake("lake"),
    Aurora("aurora");

    val path: String
        get() = "files/ribbedglass/$file.jpg"
}

internal class GlassPhoto(
    val title: StringResource,
    val author: String,
    val place: StringResource,
)

@OptIn(ExperimentalResourceApi::class)
internal suspend fun loadRibbedGlassPhotos(): List<ImageBitmap> =
    withContext(Dispatchers.Default) {
        GlassShot.entries.map { shot ->
            Res.readBytes(shot.path).decodeToImageBitmap().also {
                it.freeze()
                it.prepareToDraw()
            }
        }
    }
