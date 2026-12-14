plugins {
    alias(libs.plugins.supperpos.jvm.library)
    alias(libs.plugins.kover)
}

kover {
    reports {
        filters {
            includes {
                classes(
                    "com.supperpos.core.model.usecase.*",
                    "com.supperpos.core.model.PermissionChecker*",
                    "com.supperpos.core.model.RolePresets*"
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

dependencies {
    implementation(project(":core:core-common"))
}
