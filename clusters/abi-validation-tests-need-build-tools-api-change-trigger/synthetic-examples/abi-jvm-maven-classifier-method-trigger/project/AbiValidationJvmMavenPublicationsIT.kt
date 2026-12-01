@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

import kotlin.reflect.KClass

@MustRunOnChangesInGradle
@JvmGradlePluginTests
class AbiValidationJvmMavenPublicationsIT : KGPBaseTest() {
    @TestMetadata("base-kotlin-jvm-library")
    @GradleTest
    @MustRunOnChangesInBuildToolsApi
    fun testClassifierArtifactsAreIgnored(gradleVersion: GradleVersion) {
        var compilationsDump = ""
        project("base-kotlin-jvm-library", gradleVersion) {
            abiValidation()
            addSampleSource()
            build("updateKotlinAbi")
            compilationsDump = referenceJvmDumpFile().readText()
        }

        var dumpFromPublication = ""
        project("base-kotlin-jvm-library", gradleVersion) {
            plugins {
                id("org.gradle.maven-publish")
            }
            abiValidation {
                binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
            }
            buildScriptInjection {
                val sourcesJar = project.tasks.register("sourcesJar", Jar::class.java) { jar ->
                    jar.archiveClassifier.set("sources")
                    jar.from("src/main/kotlin")
                }
                val javadocJar = project.tasks.register("javadocJar", Jar::class.java) { jar ->
                    jar.archiveClassifier.set("javadoc")
                }
                publishing.publications.create<MavenPublication>("maven") {
                    from(this@buildScriptInjection.project.components.getByName("java"))
                    artifact(sourcesJar)
                    artifact(javadocJar)
                    groupId = this@buildScriptInjection.project.group.toString()
                    artifactId = this@buildScriptInjection.project.name
                    version = this@buildScriptInjection.project.version.toString()
                }
            }
            addSampleSource()
            build("updateKotlinAbi")
            dumpFromPublication = referenceJvmDumpFile().readText()
        }
        assertEquals(compilationsDump, dumpFromPublication)
    }
}

private fun GradleProject.addSampleSource() {
    kotlinSourcesDir().source("org/jetbrains/tests") { SOURCE_FILE }
}

private const val SOURCE_FILE = """fun function() {
    println("Hello, world!")
}

class Foo {
    fun bar() {
    }
}"""

private annotation class Tag(val value: String)

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:BuildToolsApi")
annotation class MustRunOnChangesInBuildToolsApi

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("JvmKGP")
annotation class JvmGradlePluginTests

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
    fun kotlinSourcesDir(sourceSet: String = "main"): Path = object : Path {}
}
class TestProject(projectName: String) : GradleProject(projectName)
class GradleProjectBuildScriptInjectionContext(val project: Project, val publishing: PublishingExtension)
interface Project {
    val tasks: TaskContainer
    val components: SoftwareComponentContainer
    val group: Any
    val name: String
    val version: Any
}
interface Task
interface TaskProvider<out TaskType : Task>
interface TaskContainer {
    fun <TaskType : Task> register(name: String, type: Class<TaskType>, configure: (TaskType) -> Unit): TaskProvider<TaskType>
}
class Class<Type : Any>
val <Type : Any> KClass<Type>.java: Class<Type> get() = Class()
interface Jar : Task {
    val archiveClassifier: Property<String>
    fun from(vararg sourcePaths: Any)
}
interface SoftwareComponent
interface SoftwareComponentContainer {
    fun getByName(name: String): SoftwareComponent
}
interface PublishingExtension {
    val publications: PublicationContainer
}
interface Publication
interface PublicationContainer {
    fun <PublicationType : Publication> create(name: String, type: Class<PublicationType>, configure: (PublicationType) -> Unit): PublicationType
}
inline fun <reified PublicationType : Publication> PublicationContainer.create(name: String, crossinline configure: PublicationType.() -> Unit): PublicationType =
    create(name, PublicationType::class.java) { publication -> publication.configure() }
interface MavenArtifact
interface MavenPublication : Publication {
    var groupId: String
    var artifactId: String
    var version: String
    fun from(component: SoftwareComponent)
    fun artifact(source: Any): MavenArtifact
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
enum class BinariesSource { MAVEN_PUBLICATIONS, MAIN_COMPILATION, NON_TEST_COMPILATIONS }

fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit = {}): TestProject {
    val testProject = TestProject(projectName)
    testProject.test()
    return testProject
}
fun GradleProject.plugins(build: PluginDependenciesSpec.() -> Unit) {}
fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {}
fun Path.source(relativeFilePath: String, content: () -> String) {}
internal fun GradleProject.abiValidation() {}
internal fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {}
fun TestProject.build(vararg buildArguments: String) {}
internal fun GradleProject.referenceJvmDumpFile(dir: String? = null, overriddenProjectName: String? = null): File =
    File("${dir ?: "api"}/${overriddenProjectName ?: projectName}.api")
private fun File.readText(): String = ""
private fun <Value> assertEquals(expected: Value, actual: Value, message: String? = null) {}
