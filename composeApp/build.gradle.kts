import com.codingfeline.buildkonfig.compiler.FieldSpec
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.buildkonfig)
}

kotlin {
    jvmToolchain(24)

    android {
        namespace = "dev.johnoreilly.sportontv.shared"
        // Compose 1.13's AAR metadata requires 37.1, which release builds check.
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    jvm()

    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "composeApp"
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
            // The test bundle includes Compose's Skia engine, which only loads in a browser.
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)

            implementation(libs.koin.core)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.kotlinx.coroutines)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.multiplatform.settings.no.arg)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.multiplatform.settings.test)
        }

        androidMain.dependencies {
            implementation(libs.ktor.client.android)
        }

        jvmMain.dependencies {
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.ktor.client.java)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            npm("@js-joda/timezone", libs.versions.js.joda.timezone.get())
        }
    }
}

compose.desktop {
    application {
        mainClass = "dev.johnoreilly.sportontv.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "SportOnTV"
            packageVersion = "1.0.0"
            macOS { iconFile = project.file("icons/icon.icns") }
            linux { iconFile = project.file("icons/icon.png") }
        }
    }
}

buildkonfig {
    packageName = "dev.johnoreilly.sportontv"

    val localProperties = Properties()
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(localProperties::load)

    defaultConfigs {
        // The Cloudflare Worker in proxy/, which serves the TV guide. Set proxy_url in
        // local.properties to use another deployment, or `wrangler dev` when working on the Worker.
        buildConfigField(
            FieldSpec.Type.STRING,
            "PROXY_URL",
            localProperties["proxy_url"]?.toString() ?: "https://sportontv.joreilly.workers.dev",
        )
    }
}
