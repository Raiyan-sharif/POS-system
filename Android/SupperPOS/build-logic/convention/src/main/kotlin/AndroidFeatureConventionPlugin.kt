import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("supperpos.android.library")
                apply("supperpos.android.library.compose")
                apply("supperpos.hilt")
            }

            dependencies {
                "implementation"(project(":core:core-common"))
                "implementation"(project(":core:core-model"))
                "implementation"(project(":core:core-designsystem"))
                "implementation"(project(":core:core-ui"))

                "implementation"(libs.findLibrary("androidx-lifecycle-runtime-compose").get())
                "implementation"(libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
                "implementation"(libs.findLibrary("androidx-navigation-compose").get())
                "implementation"(libs.findLibrary("androidx-hilt-navigation-compose").get())
                "implementation"(libs.findLibrary("androidx-compose-material-icons-extended").get())
            }
        }
    }
}
