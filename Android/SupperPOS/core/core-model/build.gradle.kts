plugins {
    alias(libs.plugins.supperpos.jvm.library)
    alias(libs.plugins.kover)
}

dependencies {
    implementation(project(":core:core-common"))
}
