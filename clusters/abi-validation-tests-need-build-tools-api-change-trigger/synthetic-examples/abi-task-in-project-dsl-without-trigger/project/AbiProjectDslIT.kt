package org.jetbrains.kotlin.gradle.abi

class AbiProjectDslIT : KGPBaseTest() {
    @GradleTest
    fun checksAbi(gradleVersion: GradleVersion) {
        project("base-kotlin-jvm-library", gradleVersion) {
            build("checkKotlinAbi")
        }
    }
}

private annotation class GradleTest
open class KGPBaseTest
class GradleVersion
class TestProject

private fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit) {
    TestProject().test()
}

private fun TestProject.build(vararg buildArguments: String) {}
