package dev.johnoreilly.sportontv

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import dev.johnoreilly.sportontv.di.initKoin
import dev.johnoreilly.sportontv.ui.App

fun main() {
    initKoin()
    application {
        Window(onCloseRequest = ::exitApplication, title = "Sport on TV") {
            App()
        }
    }
}
