import com.android.build.api.variant.HostTestBuilder

plugins {
    // Android's plugin brings Kotlin with it. The Compose plugin decides which version.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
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
        versionCode = 7
        versionName = "0.7"
    }

    buildTypes {
        debug {
            // So that a debug build and the real app fit on one phone.
            applicationIdSuffix = ".debug"
            // A made-up language with longer words, to see where a translation would not fit: "English (XA)".
            isPseudoLocalesEnabled = true
        }
        release {
            // R8 would make the app smaller. What it takes away too much of shows only on a phone, so it stays off
            // until a release has been tried on some.
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
    }

    // The phone offers the languages of res/values-* in its settings, for this app alone.
    androidResources {
        generateLocaleConfig = true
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

// The tests run on the made-up parts of the debug build. See src/debug.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = false }
}

dependencies {
    implementation(project(":client"))
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.zxing.cpp)

    // Cellarion from memory: the debug build runs on it.
    debugImplementation(testFixtures(project(":client")))
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(testFixtures(project(":client")))
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Makes certificates in a test.
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
}
