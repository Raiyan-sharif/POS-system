plugins {
    alias(libs.plugins.supperpos.android.library)
    alias(libs.plugins.supperpos.hilt)
    alias(libs.plugins.kover)
}

kover {
    reports {
        filters {
            includes {
                classes(
                    "com.supperpos.core.printing.ReceiptRenderer*",
                    "com.supperpos.core.printing.EscPosEncoder*",
                    "com.supperpos.core.printing.Code128Encoder*",
                    "com.supperpos.core.printing.PrintQueueManager*"
                )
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
    namespace = "com.supperpos.core.printing"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
}
