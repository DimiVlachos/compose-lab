package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIWindowScene

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun TurnRates(enabled: Boolean, onTurn: (rate: Float, seconds: Float) -> Unit) {
    val latest by rememberUpdatedState(onTurn)
    DisposableEffect(enabled) {
        val manager = CMMotionManager()
        if (!enabled || !manager.deviceMotionAvailable) return@DisposableEffect onDispose {}
        manager.deviceMotionUpdateInterval = 1.0 / 60.0
        var last = 0.0
        manager.startDeviceMotionUpdatesToQueue(NSOperationQueue.mainQueue) { motion, _ ->
            if (motion == null) return@startDeviceMotionUpdatesToQueue
            val before = last
            last = motion.timestamp
            if (before == 0.0) return@startDeviceMotionUpdatesToQueue
            val seconds = (motion.timestamp - before).toFloat()
            // Core Motion's rotation rate has Android's sign, unlike its acceleration.
            motion.rotationRate.useContents {
                latest(turnAboutScreenUp(x.toFloat(), y.toFloat(), quarterTurns()), seconds)
            }
        }
        onDispose { manager.stopDeviceMotionUpdates() }
    }
}

private fun quarterTurns(): Int {
    val scene =
        UIApplication.sharedApplication.connectedScenes.firstOrNull { it is UIWindowScene }
            as? UIWindowScene
    return when (scene?.interfaceOrientation) {
        UIInterfaceOrientationLandscapeRight -> 1
        UIInterfaceOrientationPortraitUpsideDown -> 2
        UIInterfaceOrientationLandscapeLeft -> 3
        else -> 0
    }
}
