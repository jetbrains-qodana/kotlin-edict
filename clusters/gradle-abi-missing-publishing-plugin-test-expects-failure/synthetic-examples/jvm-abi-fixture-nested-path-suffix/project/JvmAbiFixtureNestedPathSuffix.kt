package org.jetbrains.kotlin.gradle.abi

private class JvmAbiFixtureNestedPathSuffix : KGPBaseTest() {
    fun testMissingPublishingPlugin(gradleVersion: GradleVersion) {
        project("base-kotlin-jvm-library", gradleVersion, projectPathAdditionalSuffix = "1/abi-test").run {
            abiValidation { binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS) }
            buildAndFail("updateKotlinAbi")
        }
    }
}

private class GradleVersion
private abstract class KGPBaseTest
private class UnexpectedBuildSuccess : Throwable()
private inline fun <Receiver, Result> Receiver.run(block: Receiver.() -> Result): Result = block()

private class TestProject(val gradleVersion: GradleVersion, val fixturePath: String) {
    val abi = AbiValidationExtension()
}
private fun KGPBaseTest.project(
    projectName: String,
    gradleVersion: GradleVersion,
    projectPathAdditionalSuffix: String = "",
): TestProject = TestProject(gradleVersion, "$projectName/$projectPathAdditionalSuffix")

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
        if (argument == "updateKotlinAbi" && abi.binariesSource.value == BinariesSource.MAVEN_PUBLICATIONS) {
            throw UnexpectedBuildSuccess()
        }
    }
}
