@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidIT : KGPBaseTest() {
    @DisplayName("KT-78525 (Android)")
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testAndroidCompatibilityWithBcv(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        androidProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation { }
            build("updateKotlinAbi")
            build("checkKotlinAbi")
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

@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class DisplayName(val value: String)

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleAndroidTest

@Target(AnnotationTarget.ANNOTATION_CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Tag(val value: String)

@RequiresOptIn
@MustBeDocumented
annotation class ExperimentalAbiValidation

class GradleVersion

annotation class JdkVersions {
    class ProvidedJdk
}

abstract class KGPBaseTest
open class GradleProject
class TestProject : GradleProject()

internal fun KGPBaseTest.androidProject(
    gradleVersion: GradleVersion,
    agpVersion: String,
    jdkVersion: JdkVersions.ProvidedJdk,
    buildCache: Boolean = false,
    configuration: TestProject.() -> Unit,
) {
    TestProject().configuration()
}

interface AbiValidationExtension
internal fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {}

class BuildResult
fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {}
