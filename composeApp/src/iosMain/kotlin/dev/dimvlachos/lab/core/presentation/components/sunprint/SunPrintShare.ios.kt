package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.dimvlachos.lab.core.presentation.ui.LocalHostViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIViewController

@Composable
internal actual fun rememberPictureSharing(): PictureSharing {
    val host = LocalHostViewController.current
    return remember(host) { IosPictureSharing(host) }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosPictureSharing(private val host: UIViewController?) : PictureSharing {
    private val directory =
        NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true)
            .first()
            .toString() + "/sunprint"

    override val folder =
        object : PictureFolder {
            private val files = NSFileManager.defaultManager

            override fun names(): List<String> =
                files.contentsOfDirectoryAtPath(directory, null)?.map { it.toString() }.orEmpty()

            override fun write(name: String, bytes: ByteArray) {
                files.createDirectoryAtPath(directory, true, null, null)
                val data = bytes.usePinned {
                    NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong())
                }
                check(files.createFileAtPath("$directory/$name", data, null)) { "Not written" }
            }

            override fun delete(name: String) {
                files.removeItemAtPath("$directory/$name", null)
            }
        }

    override suspend fun encode(picture: SharedPicture): ByteArray = skiaPng(picture)

    override fun open(name: String, closed: () -> Unit) {
        val from = checkNotNull(host) { "No view controller to share from" }
        // A second presentation is dropped without a word, and [closed] would never be called.
        check(from.presentedViewController == null) { "Something else is presented" }
        val sheet =
            UIActivityViewController(
                activityItems = listOf(NSURL.fileURLWithPath("$directory/$name")),
                applicationActivities = null,
            )
        sheet.completionWithItemsHandler = { _, _, _, _ -> closed() }
        from.presentViewController(sheet, animated = true, completion = null)
    }
}
