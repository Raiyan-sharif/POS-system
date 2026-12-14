plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.staff"
}

dependencies {
    implementation(project(":core:core-data"))
}
