plugins {
    alias(libs.plugins.supperpos.android.library)
}

android {
    namespace = "com.supperpos.core.testing"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(libs.junit)
    implementation(libs.kotlinx.coroutines.test)
}
