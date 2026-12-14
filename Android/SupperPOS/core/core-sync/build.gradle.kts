plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

kover {
    reports {
        filters {
            includes {
                classes("com.supperpos.core.sync.LocalAndCloudBackupManager")
            }
        }
        verify {
            rule {
                minBound(85)
            }
        }
    }
}

android {
    namespace = "com.supperpos.core.sync"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(project(":core:core-database"))
    implementation(project(":core:core-datastore"))
    implementation(project(":core:core-network"))
    implementation(project(":core:core-data"))
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:core-testing"))
    testImplementation(libs.androidx.datastore.preferences)
}
