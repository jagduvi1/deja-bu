plugins {
    // Android's plugin brings Kotlin with it. The Compose plugin decides which version.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.cellarion.scan"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.cellarion.scan"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        debug {
            // So that a debug build and the real app fit on one phone.
            applicationIdSuffix = ".debug"
            // A made-up language with longer words, to see where a translation would not fit: "English (XA)".
            isPseudoLocalesEnabled = true
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        // New versions come out all the time. That is no reason for a build to fail.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }

    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { test ->
            test.maxHeapSize = "1g"
            // PicturesTest writes to app/build/pictures.
            test.systemProperty("roborazzi.test.record", "true")
            test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        }
    }
}

// The camera, the text reader and the browser are not built yet, so there is nothing to release: only the debug build
// has parts to run on, and they are made up. See src/debug.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enable = false }
}

dependencies {
    implementation(project(":client"))
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)

    // Cellarion from memory: the debug build runs on it.
    debugImplementation(testFixtures(project(":client")))
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(testFixtures(project(":client")))
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
}
