@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@AndroidGradlePluginTests
class AbiValidationAndroidKmpIT : KGPBaseTest() {
    @AndroidTestVersions(minVersion = TestVersions.AGP.AGP_88, additionalVersions = [TestVersions.AGP.AGP_811])
    @GradleAndroidTest
    @MustRunOnChangesInBuildToolsApi
    fun testNonTestCompilationsExcludeTestSources(
        gradleVersion: GradleVersion,
        agpVersion: String,
        jdkVersion: JdkVersions.ProvidedJdk,
    ) {
        androidKmpLibraryProject(gradleVersion, agpVersion, jdkVersion) {
            abiValidation {
                binariesSource.set(BinariesSource.NON_TEST_COMPILATIONS)
            }
            buildScriptInjection {
                kotlinMultiplatform.androidLibrary {
                    withHostTest {}
                    withDeviceTest {}
                }
                val sourceSets = kotlinMultiplatform.sourceSets
                val customMain = sourceSets.create("customMain")
                customMain.dependsOn(sourceSets.getByName("commonMain"))
                sourceSets.getByName("androidMain").dependsOn(customMain)
            }

            kotlinSourcesDir("commonMain").source("CommonClass.kt") { "class CommonClass" }
            kotlinSourcesDir("customMain").source("CustomClass.kt") { "class CustomClass" }
            kotlinSourcesDir("androidMain").source("AndroidClass.kt") { "class AndroidClass" }
            kotlinSourcesDir("androidHostTest").source("HostTestClass.kt") { "class HostTestClass" }
            kotlinSourcesDir("androidDeviceTest").source("DeviceTestClass.kt") { "class DeviceTestClass" }
            build("updateKotlinAbi")

            val dumpFile = referenceMixedAndroidDumpFile()
            assertFileExists(dumpFile)
            val expectedDump = "public final class AndroidClass {\n\tpublic fun <init> ()V\n}\n\n" +
                "public final class CommonClass {\n\tpublic fun <init> ()V\n}\n\n" +
                "public final class CustomClass {\n\tpublic fun <init> ()V\n}\n\n"
            assertDumpsEqual(expectedDump, dumpFile)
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
private fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}): BuildResult = null!!
private fun Path.source(relativeFilePath: String, content: () -> String) {}
private fun GradleProject.referenceMixedAndroidDumpFile(): File = null!!
private fun assertFileExists(file: File, message: String? = null) {}
private fun assertDumpsEqual(expected: String, actualFile: File) {}

@RequiresOptIn
annotation class ExperimentalAbiValidation
@ExperimentalAbiValidation
interface AbiValidationExtension {
    val binariesSource: Property<BinariesSource>
}
@ExperimentalAbiValidation
enum class BinariesSource { MAIN_COMPILATION, NON_TEST_COMPILATIONS, MAVEN_PUBLICATIONS }
interface Property<T> {
    fun set(value: T?)
}
private fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {}
@DslMarker
annotation class BuildGradleKtsInjectionScope
@BuildGradleKtsInjectionScope
class GradleProjectBuildScriptInjectionContext(val kotlinMultiplatform: KotlinMultiplatformExtension)
private fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {}
interface KotlinMultiplatformExtension {
    val sourceSets: NamedDomainObjectContainer<KotlinSourceSet>
}
interface NamedDomainObjectContainer<T> {
    fun create(name: String): T
    fun getByName(name: String): T
}
interface KotlinSourceSet {
    fun dependsOn(other: KotlinSourceSet)
}
private fun KotlinMultiplatformExtension.androidLibrary(action: KotlinMultiplatformAndroidLibraryTarget.() -> Unit) {}
interface KotlinMultiplatformAndroidLibraryTarget {
    fun withHostTest(action: KotlinMultiplatformAndroidHostTest.() -> Unit)
    fun withDeviceTest(action: KotlinMultiplatformAndroidDeviceTest.() -> Unit)
}
interface KotlinMultiplatformAndroidHostTest
interface KotlinMultiplatformAndroidDeviceTest
