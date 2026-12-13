plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.hilt)
}

android {
    namespace = "com.supperpos.core.printing"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
}
