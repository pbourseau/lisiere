plugins {
    alias(libs.plugins.android.application) apply false
    // Fixe la version de Kotlin, qu'AGP embarque sinon dans une version plus ancienne.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
