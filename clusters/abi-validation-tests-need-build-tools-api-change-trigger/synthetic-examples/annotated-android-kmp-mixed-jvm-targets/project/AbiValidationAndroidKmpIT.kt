@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidKmpIT : KGPBaseTest() {
    @AndroidTestVersions(minVersion = TestVersions.AGP.AGP_88, additionalVersions = [TestVersions.AGP.AGP_811])
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testMixed(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        androidKmpLibraryProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation()
            buildScriptInjection {
                kotlinMultiplatform.jvm()
            }

            kotlinSourcesDir("commonMain").source("CommonClass.kt") { "class CommonClass" }
            kotlinSourcesDir("androidMain").source("AndroidClass.kt") { "class AndroidClass" }
            kotlinSourcesDir("jvmMain").source("JvmClass.kt") { "class JvmClass" }
            build("updateKotlinAbi")

            val androidDumpFile = referenceMixedAndroidDumpFile()
            assertFileExists(androidDumpFile)
            val expectedAndroidDump = "public final class AndroidClass {\n\tpublic fun <init> ()V\n}\n\n" +
                "public final class CommonClass {\n\tpublic fun <init> ()V\n}\n\n"
            assertDumpsEqual(expectedAndroidDump, androidDumpFile)

            val jvmDumpFile = referenceMixedJvmDumpFile()
            assertFileExists(jvmDumpFile)
            val expectedJvmDump = "public final class CommonClass {\n\tpublic fun <init> ()V\n}\n\n" +
                "public final class JvmClass {\n\tpublic fun <init> ()V\n}\n\n"
            assertDumpsEqual(expectedJvmDump, jvmDumpFile)
        }
    }
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Tag(val value: String)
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

object TestVersions {
    object AGP {
        const val AGP_88 = "8.8.2"
        const val AGP_811 = "8.11.2"
        const val AGP_94 = "9.4.1"
    }
}
annotation class JdkVersions {
    class ProvidedJdk
}
@RequiresOptIn
annotation class ExperimentalAbiValidation
abstract class GradleVersion
abstract class KGPBaseTest
open class GradleProject {
    fun kotlinSourcesDir(sourceSet: String = "main"): Path = null!!
}
class TestProject : GradleProject()
interface BuildResult
interface Path
interface File
private fun KGPBaseTest.androidKmpLibraryProject(
    gradleVersion: GradleVersion,
    agpVersion: String,
    jdkVersion: JdkVersions.ProvidedJdk,
    buildCache: Boolean = false,
    configuration: TestProject.() -> Unit,
) {}
private fun GradleProject.abiValidation() {}
private fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}): BuildResult = null!!
private fun Path.source(relativeFilePath: String, content: () -> String) {}
private fun GradleProject.referenceMixedAndroidDumpFile(): File = null!!
private fun GradleProject.referenceMixedJvmDumpFile(): File = null!!
private fun assertFileExists(file: File, message: String? = null) {}
private fun assertDumpsEqual(expected: String, actualFile: File) {}

@DslMarker
annotation class BuildGradleKtsInjectionScope
@BuildGradleKtsInjectionScope
class GradleProjectBuildScriptInjectionContext(val kotlinMultiplatform: KotlinMultiplatformExtension)
private fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {}
interface KotlinMultiplatformExtension : KotlinTargetContainerWithPresetFunctions
interface KotlinTargetContainerWithPresetFunctions {
    fun jvm(): KotlinJvmTarget
}
interface KotlinJvmTarget
