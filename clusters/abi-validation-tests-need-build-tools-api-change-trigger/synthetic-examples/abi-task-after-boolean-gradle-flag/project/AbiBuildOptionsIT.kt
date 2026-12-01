package org.jetbrains.kotlin.gradle.abi

class AbiBuildOptionsIT : KGPBaseTest() {
    @GradleTest
    fun checksAbiWithoutBuildCache(gradleVersion: GradleVersion) {
        val testProject = project("base-kotlin-jvm-library", gradleVersion)
        testProject.build("--no-build-cache", "checkKotlinAbi")
    }
}

private annotation class GradleTest
open class KGPBaseTest
class GradleVersion
class TestProject

private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion): TestProject = TestProject()
private fun TestProject.build(vararg buildArguments: String) {}
