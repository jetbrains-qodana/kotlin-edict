package org.jetbrains.kotlin.gradle.abi

private class KmpNamedJvmAbiTarget : KGPBaseTest() {
    fun testMissingPublishingPlugin(gradleVersion: GradleVersion) {
        project("base-kotlin-multiplatform-library", gradleVersion) {
            buildScriptInjection {
                with(kotlinMultiplatform) { jvm("desktop") }
            }
            abiValidation { binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS) }
            buildAndFail("updateKotlinAbi")
        }
    }
}

private class GradleVersion
private abstract class KGPBaseTest
private class UnexpectedBuildSuccess : Throwable()
private inline fun <Receiver, Result> with(receiver: Receiver, block: Receiver.() -> Result): Result = block(receiver)

private class TestProject(val gradleVersion: GradleVersion, val fixture: String) {
    val injectionContext = GradleProjectBuildScriptInjectionContext()
    val abi = AbiValidationExtension()
}
private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit): TestProject {
    val project = TestProject(gradleVersion, projectName)
    project.test()
    return project
}

private class KotlinMultiplatformExtension {
    var jvmTargetName: String? = null
    fun jvm(name: String = "jvm") { jvmTargetName = name }
}
private class GradleProjectBuildScriptInjectionContext {
    val kotlinMultiplatform = KotlinMultiplatformExtension()
}
private fun TestProject.buildScriptInjection(injection: GradleProjectBuildScriptInjectionContext.() -> Unit) =
    injectionContext.injection()

private enum class BinariesSource { MAIN_COMPILATION, MAVEN_PUBLICATIONS }
private class Property<Value>(var value: Value) {
    fun set(newValue: Value) { value = newValue }
}
private class AbiValidationExtension {
    val binariesSource = Property(BinariesSource.MAIN_COMPILATION)
}
private fun TestProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) = abi.configuration()
private fun TestProject.buildAndFail(vararg buildArguments: String) {
    for (argument in buildArguments) {
        if (argument == "updateKotlinAbi" && injectionContext.kotlinMultiplatform.jvmTargetName != null &&
            abi.binariesSource.value == BinariesSource.MAVEN_PUBLICATIONS
        ) {
            throw UnexpectedBuildSuccess()
        }
    }
}
