plugins {
    alias(libs.plugins.supperpos.android.application)
    alias(libs.plugins.supperpos.hilt)
}

android {
    namespace = "com.supperpos.app"

    defaultConfig {
        applicationId = "com.supperpos.app"
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "com.supperpos.app.HiltTestRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-model"))
    implementation(project(":core:core-database"))
    implementation(project(":core:core-datastore"))
    implementation(project(":core:core-network"))
    implementation(project(":core:core-data"))
    implementation(project(":core:core-sync"))
    implementation(project(":core:core-printing"))
    implementation(project(":core:core-designsystem"))
    implementation(project(":core:core-ui"))

    implementation(project(":feature:feature-auth"))
    implementation(project(":feature:feature-onboarding"))
    implementation(project(":feature:feature-dashboard"))
    implementation(project(":feature:feature-sales"))
    implementation(project(":feature:feature-products"))
    implementation(project(":feature:feature-inventory"))
    implementation(project(":feature:feature-purchases"))
    implementation(project(":feature:feature-customers"))
    implementation(project(":feature:feature-expenses"))
    implementation(project(":feature:feature-reports"))
    implementation(project(":feature:feature-staff"))
    implementation(project(":feature:feature-settings"))
    implementation(project(":feature:feature-restaurant"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
}
