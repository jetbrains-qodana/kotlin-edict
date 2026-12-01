@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidKmpIT : KGPBaseTest() {
    @AndroidTestVersions(minVersion = TestVersions.AGP.AGP_88, additionalVersions = [TestVersions.AGP.AGP_811])
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testCheckFailsOnAndroidAbiChange(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        androidKmpLibraryProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation()
            kotlinSourcesDir("androidMain").source("AndroidClass.kt") { "class AndroidClass" }
            build("updateKotlinAbi")
            build("checkKotlinAbi")

            kotlinSourcesDir("androidMain").source("AndroidClass.kt") {
                "class AndroidClass {\n    fun newApi(): Int = 42\n}"
            }
            buildAndFail("checkKotlinAbi") {
                assertTasksFailed(":checkKotlinAbi")
                assertOutputContains("public final fun newApi ()I")
            }
        }
    }
}

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:BuildToolsApi")
annotation class MustRunOnChangesInBuildToolsApi

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("AndroidKGP")
annotation class AndroidGradlePluginTests

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class AndroidTestVersions(
    val minVersion: String = TestVersions.AGP.AGP_88,
    val maxVersion: String = TestVersions.AGP.AGP_94,
    val additionalVersions: Array<String> = [],
)

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@AndroidTestVersions
annotation class GradleAndroidTest

@Target(AnnotationTarget.ANNOTATION_CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Tag(val value: String)

@RequiresOptIn
@MustBeDocumented
annotation class ExperimentalAbiValidation

object TestVersions {
    object AGP {
        const val AGP_88 = "8.8.2"
        const val AGP_811 = "8.11.2"
        const val AGP_94 = "9.4.1"
    }
}

class GradleVersion

annotation class JdkVersions {
    class ProvidedJdk
}

abstract class KGPBaseTest
class Path(val location: String)
open class GradleProject {
    fun kotlinSourcesDir(sourceSet: String = "main"): Path = Path("src/$sourceSet/kotlin")
}
class TestProject : GradleProject()

internal fun KGPBaseTest.androidKmpLibraryProject(
    gradleVersion: GradleVersion,
    agpVersion: String,
    jdkVersion: JdkVersions.ProvidedJdk,
    buildCache: Boolean = false,
    configuration: TestProject.() -> Unit,
) {
    TestProject().configuration()
}

internal fun GradleProject.abiValidation() {}
fun Path.source(relativeFilePath: String, content: () -> String) {}

class BuildResult
fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {}
fun TestProject.buildAndFail(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {
    BuildResult().assertions()
}
fun BuildResult.assertTasksFailed(vararg taskPaths: String) {}
fun BuildResult.assertOutputContains(
    expectedSubString: String,
    message: String = "Build output does not contain \"$expectedSubString\"",
) {}
