package dev.johnoreilly.sportontv.di

import com.russhwolf.settings.Settings
import dev.johnoreilly.sportontv.BuildKonfig
import dev.johnoreilly.sportontv.data.GuideApi
import dev.johnoreilly.sportontv.data.GuideRepository
import dev.johnoreilly.sportontv.data.TvListingsRepository
import dev.johnoreilly.sportontv.ui.ListingsViewModel
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import kotlin.time.Clock

val appModule = module {
    single {
        HttpClient {
            install(HttpTimeout) { requestTimeoutMillis = 20_000 }
        }
    }
    single { GuideApi(get(), BuildKonfig.PROXY_URL) }
    single<TvListingsRepository> { GuideRepository(get()) }
    single { Settings() }
    viewModel { ListingsViewModel(get(), Clock.System.todayIn(TimeZone.currentSystemDefault()), get()) }
}

fun initKoin(appDeclaration: KoinAppDeclaration = {}) {
    startKoin {
        appDeclaration()
        modules(appModule)
    }
}
