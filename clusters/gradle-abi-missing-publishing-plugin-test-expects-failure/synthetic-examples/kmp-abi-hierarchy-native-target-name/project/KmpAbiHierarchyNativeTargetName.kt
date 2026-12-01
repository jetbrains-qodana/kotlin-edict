package org.jetbrains.kotlin.gradle.abi

private class KmpAbiHierarchyNativeTargetName : KGPBaseTest() {
    fun testMissingPublishingPlugin(gradleVersion: GradleVersion) {
        project("base-kotlin-multiplatform-library", gradleVersion) {
            buildScriptInjection {
                with(kotlinMultiplatform) {
                    jvm()
                    linuxX64("native")
                }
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
private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit) {
    TestProject(gradleVersion, projectName).test()
}
private class KotlinMultiplatformExtension {
    var jvmTargetDeclared = false
    var linuxTargetName: String? = null
    fun jvm() { jvmTargetDeclared = true }
    fun linuxX64(name: String) { linuxTargetName = name }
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
        if (argument == "updateKotlinAbi" && injectionContext.kotlinMultiplatform.jvmTargetDeclared &&
            abi.binariesSource.value == BinariesSource.MAVEN_PUBLICATIONS
        ) {
            throw UnexpectedBuildSuccess()
        }
    }
}
