package org.jetbrains.kotlin.gradle.abi

class AbiExcludedTaskIT : KGPBaseTest() {
    @GradleTest
    fun checksWithoutRunningAbi(gradleVersion: GradleVersion) {
        val testProject = project("base-kotlin-jvm-library", gradleVersion)
        testProject.build("check", "-x", "checkKotlinAbi")
    }
}

private annotation class GradleTest
open class KGPBaseTest
class GradleVersion
class TestProject

private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion): TestProject = TestProject()
private fun TestProject.build(vararg buildArguments: String) {}
