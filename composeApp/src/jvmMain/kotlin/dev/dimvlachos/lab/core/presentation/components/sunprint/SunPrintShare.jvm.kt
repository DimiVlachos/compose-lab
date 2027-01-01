package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.File

@Composable
internal actual fun rememberPictureSharing(): PictureSharing = remember { DesktopPictureSharing() }

// The desktop target only runs the tests and has no share sheet.
private class DesktopPictureSharing : PictureSharing {
    private val directory = File(System.getProperty("java.io.tmpdir"), "sunprint")

    override val folder =
        object : PictureFolder {
            override fun names(): List<String> = directory.list()?.toList().orEmpty()

            override fun write(name: String, bytes: ByteArray) {
                directory.mkdirs()
                File(directory, name).writeBytes(bytes)
            }

            override fun delete(name: String) {
                File(directory, name).delete()
            }
        }

    override suspend fun encode(picture: SharedPicture): ByteArray = skiaPng(picture)

    override fun open(name: String, closed: () -> Unit) {
        error("No share sheet on the desktop")
    }
}
