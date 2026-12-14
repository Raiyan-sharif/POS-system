plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.settings"
}

dependencies {
    implementation(project(":core:core-data"))
    implementation(project(":core:core-datastore"))
    implementation(project(":core:core-network"))
    implementation(project(":core:core-printing"))
    implementation(project(":core:core-sync"))
    testImplementation(project(":core:core-testing"))
}
