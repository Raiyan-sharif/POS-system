plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.products"
}

dependencies {
    implementation(project(":core:core-data"))
    implementation(project(":core:core-datastore"))
    implementation(project(":core:core-printing"))
    implementation(libs.coil.compose)
    testImplementation(project(":core:core-testing"))
}
