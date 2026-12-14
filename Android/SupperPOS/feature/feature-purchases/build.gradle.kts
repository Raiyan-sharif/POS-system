plugins {
    alias(libs.plugins.supperpos.android.feature)
}

android {
    namespace = "com.supperpos.feature.purchases"
}

dependencies {
    implementation(project(":core:core-data"))
    implementation(project(":core:core-datastore"))
    testImplementation(project(":core:core-testing"))
}
