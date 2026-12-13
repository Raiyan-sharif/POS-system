plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.android.library.compose)
}

android {
    namespace = "com.supperpos.core.ui"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(project(":core:core-designsystem"))
    implementation(libs.androidx.compose.material.icons.extended)
}
