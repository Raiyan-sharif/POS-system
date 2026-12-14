plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.auth"
}

dependencies {
    implementation(project(":core:core-data"))
}
