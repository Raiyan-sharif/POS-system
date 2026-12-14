plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.onboarding"
}

dependencies {
    implementation(project(":core:core-data"))
    implementation(project(":core:core-network"))
}
