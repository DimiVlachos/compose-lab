package dev.dimvlachos.lab

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val record = intent.getBooleanExtra("record", false)
        // Not the activity's enableEdgeToEdge: that one sets the bars up again each time the phone
        // turns, which puts a scrim behind three-button navigation and resets the icons' colours.
        WindowCompat.enableEdgeToEdge(window)
        super.onCreate(savedInstanceState)
        val demoId = intent.getStringExtra("demo")
        val label = intent.getBooleanExtra("label", false)
        if (record) enterRecordMode()
        setContent { App(initialDemoId = demoId, record = record, label = label) }
    }

    private fun enterRecordMode() {
        // A clip is always dark, even when the app was last left in light mode: the window
        // behind Compose's first frame is dark too.
        window.setBackgroundDrawable(ColorDrawable(getColor(R.color.lab_record_background)))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes =
            window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
