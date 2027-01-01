package dev.dimvlachos.lab.core.presentation.components.sunprint

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import java.io.File

// The app's manifest declares a FileProvider under this name, limited to this folder.
private const val AuthoritySuffix = ".sunprint"
private const val Directory = "sunprint"

@Composable
internal actual fun rememberPictureSharing(): PictureSharing {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val owner = LocalLifecycleOwner.current
    val sharing = remember(context, activity) { AndroidPictureSharing(context, activity) }
    // The sheet reports nothing when it closes; coming back to the screen is how we know.
    DisposableEffect(owner, sharing) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) sharing.resumed()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return sharing
}

private class AndroidPictureSharing(
    private val context: Context,
    private val activity: Activity?,
) : PictureSharing {
    private var closed: (() -> Unit)? = null

    private val directory
        get() = File(context.cacheDir, Directory)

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

    override suspend fun encode(picture: SharedPicture): ByteArray {
        val bitmap =
            Bitmap.createBitmap(
                picture.pixels,
                picture.width,
                picture.height,
                Bitmap.Config.ARGB_8888,
            )
        try {
            bitmap.setHasAlpha(false)
            val out = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "No PNG" }
            return out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    override fun open(name: String, closed: () -> Unit) {
        val from = checkNotNull(activity) { "No activity to share from" }
        val uri =
            FileProvider.getUriForFile(
                context,
                context.packageName + AuthoritySuffix,
                File(directory, name),
            )
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        from.startActivity(Intent.createChooser(send, null))
        this.closed = closed
    }

    fun resumed() {
        closed?.invoke()
        closed = null
    }
}
