@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@MustRunOnChangesInBuildToolsApi
@JvmGradlePluginTests
class AbiValidationJvmIT : KGPBaseTest() {
    @GradleTest
    fun testForEnabledAbiValidation(gradleVersion: GradleVersion) {
        jvmProject(gradleVersion) {
            abiValidation()
            build("updateKotlinAbi")
            build("check") {
                assertTasksExecuted(":checkKotlinAbi")
            }
        }
    }
}

private annotation class Tag(val value: String)

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:BuildToolsApi")
annotation class MustRunOnChangesInBuildToolsApi

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("JvmKGP")
annotation class JvmGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleTest

@RequiresOptIn
@MustBeDocumented
annotation class ExperimentalAbiValidation

abstract class KGPBaseTest
abstract class GradleVersion
open class GradleProject
class TestProject : GradleProject()
interface BuildResult

internal fun KGPBaseTest.jvmProject(
    gradleVersion: GradleVersion,
    buildCache: Boolean = false,
    configuration: TestProject.() -> Unit,
) {
    TestProject().configuration()
}

internal fun GradleProject.abiValidation() {}

fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {}
fun BuildResult.assertTasksExecuted(vararg taskPaths: String) {}
