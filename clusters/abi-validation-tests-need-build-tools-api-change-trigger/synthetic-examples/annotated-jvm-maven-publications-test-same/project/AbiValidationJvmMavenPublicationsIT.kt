@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MustRunOnChangesInGradle
@JvmGradlePluginTests
class AbiValidationJvmMavenPublicationsIT : KGPBaseTest() {
    @TestMetadata("base-kotlin-jvm-library")
    @GradleTest
    @MustRunOnChangesInBuildToolsApi
    fun testSame(gradleVersion: GradleVersion) {
        val compilations = project("base-kotlin-jvm-library", gradleVersion)
        compilations.abiValidation()
        compilations.addSampleSource()
        compilations.build("updateKotlinAbi")
        val compilationsDump = compilations.referenceJvmDumpFile().readText()

        val publication = project("base-kotlin-jvm-library", gradleVersion)
        publication.plugins {
            id("org.gradle.maven-publish")
        }
        publication.abiValidation {
            binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
        }
        publication.buildScriptInjection {
            publishing.publications.create<MavenPublication>("maven") {
                from(this@buildScriptInjection.project.components.getByName("java"))
                groupId = this@buildScriptInjection.project.group.toString()
                artifactId = this@buildScriptInjection.project.name
                version = this@buildScriptInjection.project.version.toString()
            }
        }
        publication.addSampleSource()
        publication.build("updateKotlinAbi")
        val dumpFromPublication = publication.referenceJvmDumpFile().readText()

        assertEquals(compilationsDump, dumpFromPublication)
    }
}

private fun GradleProject.addSampleSource() {
    kotlinSourcesDir().source("org/jetbrains/tests") {
        """
        fun function() {
            println("Hello, world!")
        }
        class Foo {
            fun bar() {
            }
        }
        """
    }
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Tag(val value: String)
@Tag("contract:BuildToolsApi")
annotation class MustRunOnChangesInBuildToolsApi
@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle
@Tag("JvmKGP")
@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class JvmGradlePluginTests
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleTest
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class TestMetadata(val value: String)
@RequiresOptIn
annotation class ExperimentalAbiValidation

abstract class KGPBaseTest
abstract class GradleVersion
open class GradleProject(val projectName: String)
class TestProject(projectName: String) : GradleProject(projectName)
interface BuildResult
private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit = {}): TestProject = null!!
private fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}): BuildResult = null!!

@ExperimentalAbiValidation
interface AbiValidationExtension {
    val binariesSource: Property<BinariesSource>
}
@ExperimentalAbiValidation
enum class BinariesSource { MAIN_COMPILATION, MAVEN_PUBLICATIONS }
interface Property<T> {
    fun set(value: T?)
}
private fun GradleProject.abiValidation() {}
private fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {}
private fun GradleProject.referenceJvmDumpFile(dir: String? = null, overriddenProjectName: String? = null): File = null!!
private fun GradleProject.kotlinSourcesDir(): Path = null!!
private interface Path
private fun Path.source(relativeFilePath: String, content: () -> String) {}
private class File
private fun File.readText(): String = null!!
private fun <T> assertEquals(expected: T, actual: T, message: String? = null) {}

interface PluginDependencySpec
interface PluginDependenciesSpec {
    fun id(id: String): PluginDependencySpec
}
private fun GradleProject.plugins(build: PluginDependenciesSpec.() -> Unit) {}
@DslMarker
annotation class BuildGradleKtsInjectionScope
@BuildGradleKtsInjectionScope
class GradleProjectBuildScriptInjectionContext(val project: Project, val publishing: PublishingExtension)
private fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {}
interface Project {
    val components: SoftwareComponentContainer
    val group: Any
    val name: String
    val version: Any
}
interface SoftwareComponentContainer {
    fun getByName(name: String): SoftwareComponent
}
interface SoftwareComponent
interface PublishingExtension {
    val publications: PublicationContainer
}
interface PublicationContainer
interface Publication
interface MavenPublication : Publication {
    var groupId: String
    var artifactId: String
    var version: String
    fun from(component: SoftwareComponent)
}
private inline fun <reified T : Publication> PublicationContainer.create(name: String, noinline configure: T.() -> Unit): T = null!!
