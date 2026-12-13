plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.android.library.compose)
}

android {
    namespace = "com.supperpos.core.designsystem"
}

dependencies {
    implementation(project(":core:core-model"))
    implementation(libs.androidx.compose.material.icons.extended)
}
