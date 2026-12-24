// The versions stand in gradle/libs.versions.toml. "apply false" loads a plugin once for all modules.
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
