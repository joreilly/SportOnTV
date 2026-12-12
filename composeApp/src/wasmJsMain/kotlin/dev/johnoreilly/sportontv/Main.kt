package dev.johnoreilly.sportontv

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.johnoreilly.sportontv.di.initKoin
import dev.johnoreilly.sportontv.ui.App
import kotlinx.browser.document

// kotlinx-datetime on Wasm only knows UTC unless this time zone database is loaded, and the app
// needs the viewer's local time.
@OptIn(ExperimentalWasmJsInterop::class)
@JsModule("@js-joda/timezone")
external object JsJodaTimeZoneModule

private val jsJodaTz = JsJodaTimeZoneModule

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    jsJodaTz
    initKoin()
    ComposeViewport(document.body!!) {
        App()
    }
}
