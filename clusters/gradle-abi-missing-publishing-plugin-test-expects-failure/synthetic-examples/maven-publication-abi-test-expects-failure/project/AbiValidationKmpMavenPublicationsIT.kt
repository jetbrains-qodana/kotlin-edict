@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MppGradlePluginTests
class AbiValidationKmpMavenPublicationsIT : KGPBaseTest() {
    @GradleTest
    fun testNoPublishPluginInKmp(
        gradleVersion: GradleVersion,
    ) {
        project(
            "base-kotlin-multiplatform-library",
            gradleVersion,
        ) {
            buildScriptInjection {
                with(kotlinMultiplatform) {
                    jvm()
                    linuxX64()
                }
            }
            abiValidation {
                binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
            }
            buildAndFail("updateKotlinAbi")
        }
    }
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class MppGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleTest

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
annotation class ExperimentalAbiValidation

private inline fun <Receiver, Result> with(receiver: Receiver, block: Receiver.() -> Result): Result = block(receiver)

class GradleVersion(val version: String)
abstract class KGPBaseTest {
    internal var hostSupportsLinuxX64 = true
}

open class GradleProject(val projectName: String) {
    private var injections: GradleProjectBuildScriptInjectionContext.() -> Unit = {}

    internal fun addInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {
        val previous = injections
        injections = {
            previous(this)
            code(this)
        }
    }

    internal fun evaluateInjections(context: GradleProjectBuildScriptInjectionContext) {
        injections(context)
    }
}

class TestProject(projectName: String, val gradleVersion: GradleVersion, private val hostSupportsLinuxX64: Boolean) :
    GradleProject(projectName) {
    internal fun executeBuild(vararg buildArguments: String): BuildResult {
        val project = Project(hostSupportsLinuxX64)
        val failure = try {
            if (projectName != "base-kotlin-multiplatform-library") throw UnknownTestProject()
            project.plugins { kotlin("multiplatform") }
            val context = GradleProjectBuildScriptInjectionContext(project)
            evaluateInjections(context)
            for (argument in buildArguments) {
                if (argument == "updateKotlinAbi") {
                    val kotlin = context.kotlinMultiplatform
                    if (!kotlin.abiValidationConfigured) throw UnknownBuildTask()
                    kotlin.abiValidation.finalizeMultiplatformVariant(project, kotlin.targets)
                }
            }
            null
        } catch (exception: Throwable) {
            exception
        }
        return BuildResult(project.diagnostics, failure)
    }
}

private class UnknownTestProject : Throwable()
private class UnknownBuildTask : Throwable()
private class UnexpectedBuildSuccess : Throwable()
private class FatalToolingDiagnostic : Throwable()

fun KGPBaseTest.project(
    projectName: String,
    gradleVersion: GradleVersion,
    test: TestProject.() -> Unit = {},
): TestProject {
    val project = TestProject(projectName, gradleVersion, hostSupportsLinuxX64)
    project.test()
    return project
}

class BuildResult(val diagnostics: DiagnosticNode?, val failure: Throwable?)
class DiagnosticNode(val diagnostic: ToolingDiagnostic, val previous: DiagnosticNode?)

fun TestProject.buildAndFail(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {
    val result = executeBuild(*buildArguments)
    if (result.failure == null) throw UnexpectedBuildSuccess()
    result.assertions()
}

@DslMarker
annotation class BuildGradleKtsInjectionScope

@BuildGradleKtsInjectionScope
class GradleProjectBuildScriptInjectionContext(val project: Project) {
    val kotlinMultiplatform get() = project.extensions.getByName("kotlin") as KotlinMultiplatformExtension
}

fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {
    addInjection(code)
}

internal fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {
    buildScriptInjection {
        (project.extensions.getByName("kotlin") as KotlinBaseExtension).abiValidation.configuration()
    }
}

class Project(internal val hostSupportsLinuxX64: Boolean) {
    val extensions = ExtensionContainer()
    internal var diagnostics: DiagnosticNode? = null
        private set

    fun plugins(configure: PluginDependenciesSpec.() -> Unit) {
        PluginDependenciesSpec(this).configure()
    }

    internal fun reportDiagnostic(diagnostic: ToolingDiagnostic) {
        diagnostics = DiagnosticNode(diagnostic, diagnostics)
        if (diagnostic.severity == KotlinToolingDiagnosticsSeverity.FATAL) throw FatalToolingDiagnostic()
    }
}

class ExtensionContainer {
    internal var kotlin: KotlinMultiplatformExtension? = null
    internal var publishing: PublishingExtension? = null

    fun getByName(name: String): Any {
        if (name != "kotlin") throw UnknownTestProject()
        return kotlin!!
    }

    fun findPublishingExtension(): PublishingExtension? = publishing
}

class PluginDependenciesSpec(private val project: Project) {
    fun kotlin(module: String) {
        if (module != "multiplatform") throw UnknownTestProject()
        project.extensions.kotlin = KotlinMultiplatformExtension(project.hostSupportsLinuxX64)
    }
}

interface KotlinBaseExtension {
    val abiValidation: AbiValidationExtension
}

class KotlinMultiplatformExtension(private val hostSupportsLinuxX64: Boolean) : KotlinBaseExtension {
    internal val targets = TargetRegistry()
    private val validation = DefaultAbiValidationExtension()
    var abiValidationConfigured: Boolean = false
        private set
    override val abiValidation: AbiValidationExtension
        get() {
            abiValidationConfigured = true
            return validation
        }

    fun jvm(): KotlinJvmTarget = jvm("jvm") { }

    fun jvm(name: String = "jvm", configure: KotlinJvmTarget.() -> Unit = {}): KotlinJvmTarget {
        val target = targets.configureOrCreate(name) { KotlinJvmTarget(name) } as KotlinJvmTarget
        target.configure()
        return target
    }

    fun linuxX64(): KotlinNativeTargetWithHostTests = linuxX64("linuxX64") { }

    fun linuxX64(
        name: String = "linuxX64",
        configure: KotlinNativeTargetWithHostTests.() -> Unit = {},
    ): KotlinNativeTargetWithHostTests {
        val target = targets.configureOrCreate(name) { KotlinNativeTargetWithHostTests(name, hostSupportsLinuxX64) }
                as KotlinNativeTargetWithHostTests
        target.configure()
        return target
    }
}

internal class TargetRegistry {
    private class Entry(val target: KotlinTarget, val next: Entry?)
    private var head: Entry? = null

    fun configureOrCreate(name: String, create: () -> KotlinTarget): KotlinTarget {
        var entry = head
        while (entry != null) {
            if (entry.target.targetName == name) return entry.target
            entry = entry.next
        }
        val target = create()
        head = Entry(target, head)
        return target
    }

    fun forEachTarget(action: (KotlinTarget) -> Unit) {
        var entry = head
        while (entry != null) {
            action(entry.target)
            entry = entry.next
        }
    }
}

interface KotlinTarget {
    val targetName: String
}

class KotlinJvmTarget(override val targetName: String) : KotlinTarget

abstract class KotlinNativeTarget : KotlinTarget {
    abstract val crossCompilationOnCurrentHostSupported: Boolean
}

class KotlinNativeTargetWithHostTests(
    override val targetName: String,
    override val crossCompilationOnCurrentHostSupported: Boolean,
) : KotlinNativeTarget()

@ExperimentalAbiValidation
interface AbiValidationExtension {
    val binariesSource: Property<BinariesSource>
}

private class DefaultAbiValidationExtension : AbiValidationExtension {
    override val binariesSource = Property(BinariesSource.MAIN_COMPILATION)
}

class Property<Value : Any>(private var value: Value) {
    fun get(): Value = value
    fun set(value: Value) {
        this.value = value
    }
}

enum class BinariesSource { MAVEN_PUBLICATIONS, MAIN_COMPILATION, NON_TEST_COMPILATIONS }

private fun AbiValidationExtension.finalizeMultiplatformVariant(project: Project, targets: TargetRegistry) {
    val binariesSource = binariesSource.get()
    if (binariesSource == BinariesSource.MAVEN_PUBLICATIONS) {
        targets.forEachTarget { target ->
            if (target is KotlinJvmTarget) project.analyzeMavenPublicationForJvm()
        }
        targets.forEachTarget { target ->
            if (target is KotlinNativeTarget && target.crossCompilationOnCurrentHostSupported) {
                project.analyzeMavenPublicationForKlib(target.targetName)
            }
        }
    }
}

interface PublishingExtension {
    val publications: MavenPublication?
}

class MavenPublication(val name: String, val next: MavenPublication?)

enum class KotlinToolingDiagnosticsSeverity { ERROR, FATAL }

class ToolingDiagnostic(val title: String, val severity: KotlinToolingDiagnosticsSeverity)

object KotlinToolingDiagnostics {
    object AbiValidationNoPublishPlugin {
        operator fun invoke() = ToolingDiagnostic("ABI Validation: no Maven publishing plugin", KotlinToolingDiagnosticsSeverity.ERROR)
    }
}

private fun Project.analyzeMavenPublicationForJvm(): MavenPublication? {
    val publishingExtension = extensions.findPublishingExtension()
    if (publishingExtension == null) {
        reportDiagnostic(KotlinToolingDiagnostics.AbiValidationNoPublishPlugin())
    }
    return publishingExtension!!.publications
}

private fun Project.analyzeMavenPublicationForKlib(targetName: String): MavenPublication? {
    val publishingExtension = extensions.findPublishingExtension()
    if (publishingExtension == null) {
        reportDiagnostic(KotlinToolingDiagnostics.AbiValidationNoPublishPlugin())
    }
    var publication = publishingExtension!!.publications
    while (publication != null) {
        if (publication.name == targetName) return publication
        publication = publication.next
    }
    return null
}
