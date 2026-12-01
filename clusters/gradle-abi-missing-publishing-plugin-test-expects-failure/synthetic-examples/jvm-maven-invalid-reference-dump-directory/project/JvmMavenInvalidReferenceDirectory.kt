package org.jetbrains.kotlin.gradle.abi

private class JvmMavenInvalidReferenceDirectory : KGPBaseTest() {
    fun testInvalidReferenceDirectory(gradleVersion: GradleVersion) {
        project("base-kotlin-jvm-library", gradleVersion).run {
            abiValidation {
                binariesSource.set(BinariesSource.MAVEN_PUBLICATIONS)
                referenceDumpDir.set(projectRoot.resolveSibling("outside-project"))
            }
            buildAndFail("updateKotlinAbi")
        }
    }
}

private class GradleVersion
private abstract class KGPBaseTest
private class UnexpectedBuildSuccess : Throwable()
private inline fun <Receiver, Result> Receiver.run(block: Receiver.() -> Result): Result = block()
private class TestDirectory(val path: String, val isInsideRoot: Boolean) {
    fun resolveSibling(name: String): TestDirectory = TestDirectory(name, isInsideRoot = false)
}
private class TestProject(val gradleVersion: GradleVersion, val projectRoot: TestDirectory) {
    val abi = AbiValidationExtension()
}
private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion): TestProject =
    TestProject(gradleVersion, TestDirectory("fixtures/$projectName", isInsideRoot = true))

private enum class BinariesSource { MAIN_COMPILATION, MAVEN_PUBLICATIONS }
private class Property<Value>(var value: Value) {
    fun set(newValue: Value) { value = newValue }
}
private class AbiValidationExtension {
    val binariesSource = Property(BinariesSource.MAIN_COMPILATION)
    val referenceDumpDir = Property(TestDirectory("api", isInsideRoot = true))
}
private fun TestProject.abiValidation(configuration: AbiValidationExtension.() -> Unit) = abi.configuration()
private fun TestProject.buildAndFail(vararg buildArguments: String) {
    for (argument in buildArguments) {
        if (argument == "updateKotlinAbi" && abi.referenceDumpDir.value.isInsideRoot) {
            throw UnexpectedBuildSuccess()
        }
    }
}
