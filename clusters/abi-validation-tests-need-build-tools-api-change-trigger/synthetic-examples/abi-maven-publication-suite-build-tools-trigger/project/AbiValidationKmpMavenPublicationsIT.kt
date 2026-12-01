@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MppGradlePluginTests
@MustRunOnChangesInBuildToolsApi
class AbiValidationKmpMavenPublicationsIT : KGPBaseTest() {
    @TestMetadata("base-kotlin-multiplatform-library")
    @GradleTest
    fun testSame(gradleVersion: GradleVersion) {
        val compilationProject = project("base-kotlin-multiplatform-library", gradleVersion)
        compilationProject.addSampleSource()
        compilationProject.buildScriptInjection {
            with(kotlinMultiplatform) {
                jvm()
                linuxX64()
                mingwX64("MINGW_CUSTOM_NAME")
            }
        }
        compilationProject.abiValidation()
        compilationProject.build("updateKotlinAbi")
        val compilationsKlibDump: String = compilationProject.referenceKlibDumpFile().readText()
        val compilationsJvmDump: String = compilationProject.referenceJvmDumpFile().readText()

        val publicationProject = project("base-kotlin-multiplatform-library", gradleVersion)
        publicationProject.plugins {
            id("org.gradle.maven-publish")
        }
        publicationProject.addSampleSource()
        publicationProject.buildScriptInjection {
            with(kotlinMultiplatform) {
                jvm()
                linuxX64()
                mingwX64("MINGW_CUSTOM_NAME")
            }
        }
        publicationProject.abiValidation {
            binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
        }
        publicationProject.build("updateKotlinAbi")
        val klibDumpFromPublication: String = publicationProject.referenceKlibDumpFile().readText()
        val jvmDumpFromPublication: String = publicationProject.referenceJvmDumpFile().readText()

        assertEquals(compilationsKlibDump, klibDumpFromPublication)
        assertEquals(compilationsJvmDump, jvmDumpFromPublication)
    }
}

private fun GradleProject.addSampleSource() {
    kotlinSourcesDir("commonMain").source("org/jetbrains/tests") { SOURCE_FILE }
}

private const val SOURCE_FILE = """fun function() {
    println("Hello, world!")
}

class Foo {
    fun bar() {
    }
}"""

private annotation class Tag(val value: String)

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("MppKGP")
annotation class MppGradlePluginTests

@Tag("contract:BuildToolsApi")
annotation class MustRunOnChangesInBuildToolsApi

@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class TestMetadata(val value: String)

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleTest

@RequiresOptIn
@MustBeDocumented
annotation class ExperimentalAbiValidation

abstract class KGPBaseTest
abstract class GradleVersion
interface Path
class File(path: String)
open class GradleProject(val projectName: String) {
    fun kotlinSourcesDir(sourceSet: String): Path = object : Path {}
}
class TestProject(projectName: String) : GradleProject(projectName)
class GradleProjectBuildScriptInjectionContext(val kotlinMultiplatform: KotlinMultiplatformExtension)
class KotlinMultiplatformExtension {
    fun jvm() {}
    fun linuxX64() {}
    fun mingwX64(name: String) {}
}
interface PluginDependencySpec
interface PluginDependenciesSpec {
    fun id(id: String): PluginDependencySpec
}
interface Property<Value> {
    fun set(value: Value?)
}
@ExperimentalAbiValidation
interface AbiValidationExtension {
    val binariesSource: Property<BinariesSource>
}
@ExperimentalAbiValidation
enum class BinariesSource { MAIN_COMPILATION, MAVEN_PUBLICATIONS }

fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit = {}): TestProject {
    val testProject = TestProject(projectName)
    testProject.test()
    return testProject
}
fun GradleProject.plugins(build: PluginDependenciesSpec.() -> Unit) {}
fun GradleProject.buildScriptInjection(injection: GradleProjectBuildScriptInjectionContext.() -> Unit) {}
fun Path.source(relativeFilePath: String, content: () -> String) {}
internal fun GradleProject.abiValidation() {}
internal fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {}
fun TestProject.build(vararg buildArguments: String) {}
internal fun GradleProject.referenceJvmDumpFile(dir: String? = null, overriddenProjectName: String? = null): File =
    File("${dir ?: "api"}/${overriddenProjectName ?: projectName}.api")
internal fun GradleProject.referenceKlibDumpFile(): File = File("api/$projectName.klib.api")
private fun File.readText(): String = ""
private inline fun <Receiver, Result> with(receiver: Receiver, block: Receiver.() -> Result): Result = receiver.block()
private fun <Value> assertEquals(expected: Value, actual: Value, message: String? = null) {}
