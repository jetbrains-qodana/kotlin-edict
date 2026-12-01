package org.jetbrains.kotlin.gradle.abi

class AbiRuntimeBuildOptionIT : KGPBaseTest() {
    @GradleTest
    fun checksAbiAfterClean(gradleVersion: GradleVersion) {
        val testProject = project("base-kotlin-jvm-library", gradleVersion)
        testProject.build("-PtestFixtureVersion=${gradleVersion.version}", "clean", "checkKotlinAbi")
    }
}

private annotation class GradleTest
open class KGPBaseTest
class GradleVersion(val version: String)
class TestProject

private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion): TestProject = TestProject()
private fun TestProject.build(vararg buildArguments: String) {}
