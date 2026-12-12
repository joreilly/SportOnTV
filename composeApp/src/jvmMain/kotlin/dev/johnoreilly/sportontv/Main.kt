package dev.johnoreilly.sportontv

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import dev.johnoreilly.sportontv.di.initKoin
import dev.johnoreilly.sportontv.ui.App
import org.jetbrains.skia.Image

fun main() {
    initKoin()
    // Shown in the title bar and, when run with `./gradlew run`, the dock or taskbar.
    val icon = object {}.javaClass.getResourceAsStream("/icon.png")!!.use {
        BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap())
    }
    application {
        Window(onCloseRequest = ::exitApplication, title = "Sport on TV", icon = icon) {
            App()
        }
    }
}
