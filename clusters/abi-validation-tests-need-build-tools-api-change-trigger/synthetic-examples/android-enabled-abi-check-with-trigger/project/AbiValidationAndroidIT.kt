@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidIT : KGPBaseTest() {
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testForEnabledAbiValidation(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        androidProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation()
            build("updateKotlinAbi")
            val tasks = buildList {
                add("check")
            }
            build(*tasks.toTypedArray()) {
                assertTasksExecuted(":checkKotlinAbi")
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

internal fun GradleProject.abiValidation() {}

class BuildResult
fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {
    BuildResult().assertions()
}
fun BuildResult.assertTasksExecuted(vararg taskPaths: String) {}

private class TaskArguments {
    private var elements = Array(0) { "" }

    fun add(element: String): Boolean {
        val previous = elements
        elements = Array(previous.size + 1) { index ->
            if (index < previous.size) previous[index] else element
        }
        return true
    }

    fun toTypedArray(): Array<String> = Array(elements.size) { index -> elements[index] }
}

private fun buildList(builderAction: TaskArguments.() -> Unit): TaskArguments {
    val list = TaskArguments()
    list.builderAction()
    return list
}
