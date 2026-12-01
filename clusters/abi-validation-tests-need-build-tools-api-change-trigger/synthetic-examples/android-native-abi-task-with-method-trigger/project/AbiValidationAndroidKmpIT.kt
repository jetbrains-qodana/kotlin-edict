@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidKmpIT : KGPBaseTest() {
    @AndroidTestVersions(minVersion = TestVersions.AGP.AGP_88, additionalVersions = [TestVersions.AGP.AGP_811])
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testAndroidWithNativeTarget(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        androidKmpLibraryProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation()
            buildScriptInjection {
                with(kotlinMultiplatform) {
                    linuxX64()
                }
            }
            build("updateKotlinAbi")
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
open class GradleProject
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

class KotlinNativeTarget
class KotlinMultiplatformExtension {
    fun linuxX64(): KotlinNativeTarget = KotlinNativeTarget()
}

class GradleProjectBuildScriptInjectionContext(val kotlinMultiplatform: KotlinMultiplatformExtension)

fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {}

private inline fun <T, R> with(receiver: T, block: T.() -> R): R = receiver.block()

class BuildResult
fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {}
