package dev.johnoreilly.sportontv

import androidx.compose.ui.window.ComposeUIViewController
import dev.johnoreilly.sportontv.di.initKoin
import dev.johnoreilly.sportontv.ui.App
import platform.UIKit.UIViewController

fun startKoinIos() = initKoin()

fun MainViewController(): UIViewController = ComposeUIViewController { App() }
