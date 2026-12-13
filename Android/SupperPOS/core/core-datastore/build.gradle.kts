plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.hilt)
}

android {
    namespace = "com.supperpos.core.datastore"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(libs.androidx.datastore.preferences)
}
