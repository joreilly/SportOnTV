package dev.johnoreilly.sportontv

import android.app.Application
import dev.johnoreilly.sportontv.di.initKoin
import org.koin.android.ext.koin.androidContext

class SportOnTvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin { androidContext(this@SportOnTvApplication) }
    }
}
