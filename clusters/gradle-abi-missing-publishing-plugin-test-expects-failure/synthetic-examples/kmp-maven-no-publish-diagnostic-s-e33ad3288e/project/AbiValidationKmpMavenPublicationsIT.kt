@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@MppGradlePluginTests
class AbiValidationKmpMavenPublicationsIT : KGPBaseTest() {
    @GradleTest
    fun testNoPublishPluginInKmp(gradleVersion: GradleVersion) {
        project("base-kotlin-multiplatform-library", gradleVersion) {
            buildScriptInjection {
                with(kotlinMultiplatform) {
                    jvm()
                    linuxX64()
                }
            }
            abiValidation {
                binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
            }
            build("updateKotlinAbi") {
                assertHasDiagnostic(KotlinToolingDiagnostics.AbiValidationNoPublishPlugin)
            }
        }
    }
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
annotation class MppGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
annotation class GradleTest

@RequiresOptIn
annotation class ExperimentalAbiValidation

class GradleVersion
abstract class KGPBaseTest
private class AssertionError(message: String) : Throwable(message)

fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit = {}): TestProject {
    val project = when (projectName) {
        "base-kotlin-multiplatform-library" -> TestProject(gradleVersion, publishingExtension = null)
        else -> throw AssertionError(projectName)
    }
    project.test()
    return project
}

private inline fun <Receiver, Result> with(receiver: Receiver, block: Receiver.() -> Result): Result = block(receiver)

class PublishingExtension(val publications: PublicationContainer)
class PublicationContainer
class KotlinJvmTarget
class KotlinNativeTarget

class KotlinMultiplatformExtension {
    internal var jvmTarget: KotlinJvmTarget? = null
        private set
    internal var linuxX64Target: KotlinNativeTarget? = null
        private set
    val abi = AbiValidationExtension()

    fun jvm(): KotlinJvmTarget {
        val target = KotlinJvmTarget()
        jvmTarget = target
        return target
    }

    fun linuxX64(): KotlinNativeTarget {
        val target = KotlinNativeTarget()
        linuxX64Target = target
        return target
    }
}

open class GradleProject(val publishingExtension: PublishingExtension?) {
    val kotlin = KotlinMultiplatformExtension()
}

class TestProject(val gradleVersion: GradleVersion, publishingExtension: PublishingExtension?) : GradleProject(publishingExtension)

@DslMarker
annotation class BuildGradleKtsInjectionScope

@BuildGradleKtsInjectionScope
class GradleProjectBuildScriptInjectionContext(val project: GradleProject) {
    val kotlinMultiplatform: KotlinMultiplatformExtension get() = project.kotlin
}

fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit) {
    GradleProjectBuildScriptInjectionContext(this).code()
}

interface Property<Value> {
    fun set(value: Value?)
}

enum class BinariesSource { MAVEN_PUBLICATIONS, MAIN_COMPILATION, NON_TEST_COMPILATIONS }

@ExperimentalAbiValidation
class AbiValidationExtension {
    internal var source: BinariesSource = BinariesSource.MAIN_COMPILATION
    val binariesSource: Property<BinariesSource> = object : Property<BinariesSource> {
        override fun set(value: BinariesSource?) {
            source = value ?: BinariesSource.MAIN_COMPILATION
        }
    }
}

internal fun GradleProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) {
    buildScriptInjection { project.kotlin.abi.configuration() }
}

open class ToolingDiagnosticFactory
object KotlinToolingDiagnostics {
    object AbiValidationNoPublishPlugin : ToolingDiagnosticFactory()
}

class BuildResult(var diagnostic: ToolingDiagnosticFactory? = null)

private fun GradleProject.analyzeMavenPublications(result: BuildResult): PublicationContainer? {
    if (publishingExtension == null) {
        result.diagnostic = KotlinToolingDiagnostics.AbiValidationNoPublishPlugin
        return null
    }
    return publishingExtension.publications
}

fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {
    val result = BuildResult()
    for (argument in buildArguments) {
        if (argument == "updateKotlinAbi" && kotlin.abi.source == BinariesSource.MAVEN_PUBLICATIONS &&
            (kotlin.jvmTarget != null || kotlin.linuxX64Target != null)
        ) {
            analyzeMavenPublications(result)
        }
    }
    result.assertions()
}

internal fun BuildResult.assertHasDiagnostic(diagnosticFactory: ToolingDiagnosticFactory) {
    if (diagnostic != diagnosticFactory) throw AssertionError("Expected diagnostic was not produced")
}
