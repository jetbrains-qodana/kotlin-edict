@file:OptIn(ExperimentalAbiValidation::class)

package org.jetbrains.kotlin.gradle.abi

@JvmGradlePluginTests
class AbiValidationJvmMavenPublicationsIT : KGPBaseTest() {
    @GradleTest
    fun testNoPublishPluginInJvm(gradleVersion: GradleVersion) {
        project("base-kotlin-jvm-library", gradleVersion).run {
            abiValidation {
                binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
            }
            buildAndFail("updateKotlinAbi")
        }
    }
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
annotation class JvmGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
annotation class GradleTest

@RequiresOptIn
annotation class ExperimentalAbiValidation

class GradleVersion
abstract class KGPBaseTest

private class AssertionError(message: String) : Throwable(message)
private inline fun <Receiver, Result> Receiver.run(block: Receiver.() -> Result): Result = block()

fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit = {}): TestProject {
    val project = when (projectName) {
        "base-kotlin-jvm-library" -> TestProject(gradleVersion, publishingExtension = null)
        else -> throw AssertionError(projectName)
    }
    project.test()
    return project
}

class PublishingExtension(val publications: PublicationContainer)
class PublicationContainer

open class GradleProject(val publishingExtension: PublishingExtension?) {
    val abi = AbiValidationExtension()
}

class TestProject(val gradleVersion: GradleVersion, publishingExtension: PublishingExtension?) : GradleProject(publishingExtension)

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
    abi.configuration()
}

open class ToolingDiagnosticFactory
object KotlinToolingDiagnostics {
    object AbiValidationNoPublishPlugin : ToolingDiagnosticFactory()
}

class BuildResult(var diagnostic: ToolingDiagnosticFactory? = null)

private fun GradleProject.analyzeMavenPublicationForJvm(result: BuildResult): PublicationContainer {
    if (publishingExtension == null) {
        result.diagnostic = KotlinToolingDiagnostics.AbiValidationNoPublishPlugin
    }
    return publishingExtension!!.publications
}

fun TestProject.buildAndFail(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {
    val result = BuildResult()
    try {
        for (argument in buildArguments) {
            if (argument == "updateKotlinAbi" && abi.source == BinariesSource.MAVEN_PUBLICATIONS) {
                analyzeMavenPublicationForJvm(result)
            }
        }
    } catch (failure: Throwable) {
        result.assertions()
        return
    }
    throw AssertionError("Expected Gradle build to fail")
}
