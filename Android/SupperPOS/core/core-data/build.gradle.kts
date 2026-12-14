plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.supperpos.core.data"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(project(":core:core-database"))
    implementation(project(":core:core-datastore"))
    implementation(project(":core:core-network"))

    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.androidx.datastore.preferences)
}
