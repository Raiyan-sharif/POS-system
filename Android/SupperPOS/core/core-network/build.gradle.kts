plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.supperpos.core.network"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(libs.kotlinx.serialization.json)
}
