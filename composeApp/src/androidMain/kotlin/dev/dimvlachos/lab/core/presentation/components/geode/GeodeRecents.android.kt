package dev.dimvlachos.lab.core.presentation.components.geode

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

// Before Android 13 only FLAG_SECURE does this, and it would block screenshots and recordings too.
@Composable
internal actual fun KeepOutOfRecents(kept: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity, kept) {
        if (kept) activity.setRecentsScreenshotEnabled(false)
        onDispose { if (kept) activity.setRecentsScreenshotEnabled(true) }
    }
}
