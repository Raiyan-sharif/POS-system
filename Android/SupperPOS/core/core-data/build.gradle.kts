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
                classes("com.supperpos.core.data.inventory.StockIntegrityChecker")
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
    testImplementation(project(":core:core-testing"))
    testImplementation(project(":core:core-sync"))
    testImplementation(project(":core:core-printing"))
    testImplementation(libs.androidx.datastore.preferences)
}
