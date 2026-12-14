plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.expenses"
}

dependencies {
    implementation(project(":core:core-data"))
    implementation(project(":core:core-datastore"))
    implementation(libs.coil.compose)
    testImplementation(project(":core:core-testing"))
}
