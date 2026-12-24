plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    kotlin("plugin.compose")
    id("com.yandex.demeter.compose")
}

kotlin {
    androidLibrary {
        namespace = "com.yandex.demeter.showcase.kmp"
        // The AGP KMP plugin ignores compileSdk minorApiLevel, so this module compiles against android-36.
        compileSdk = 36
        minSdk = 22
    }

    jvmToolchain(17)

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.material)
        }
        androidMain.dependencies {
            compileOnly(projects.profilerComposePlugin)
        }
    }
}

// A KMP library has a single variant that both debug and release app builds consume.
// The showcase ships Demeter in every build type, so the plugin can stay enabled here.
demeterCompose {
    enabled = true
}
