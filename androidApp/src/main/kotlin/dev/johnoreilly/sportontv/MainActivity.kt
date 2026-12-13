package dev.johnoreilly.sportontv

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.johnoreilly.sportontv.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Android TV has no touchscreen, so there's nothing to pull with.
        val touchscreen = packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        setContent { App(pullToRefresh = touchscreen) }
    }
}
