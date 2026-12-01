package org.jetbrains.kotlin.gradle

@MustRunOnChangesInGradle
@WasmWasiGradlePluginTests
class KotlinWasmWasiGradlePluginIT : KGPBaseTest() {
    override val defaultBuildOptions: BuildOptions
        get() = super.defaultBuildOptions.disableIsolatedProjectsBecauseOfJsAndWasmKT75899()

    @TestMetadata("wasm-wasmtime-test")
    @DisplayName("Check wasi target with wasmtime")
    @GradleTest
    fun wasiWasmtimeTarget(gradleVersion: GradleVersion) {
        project("wasm-wasmtime-test", gradleVersion) {
            wasmWasiTest("Wasmtime")
        }
    }

    private fun TestProject.wasmWasiTest(engine: String, engineSetup: String = engine) {
        build(":wasmWasiTest") {
            assertTasksExecuted(":kotlinWasm${engineSetup}Setup")
            assertTasksExecuted(":compileKotlinWasmWasi")
            assertTasksExecuted(":wasmWasi${engine}Test")
        }
    }
}

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("WasmKGP")
@Tag("WasmWasiKGP")
@MustRunOnChangesInWasm
annotation class WasmWasiGradlePluginTests

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:Wasm")
annotation class MustRunOnChangesInWasm

@Target(AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Repeatable
annotation class Tag(val value: String)

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleTest

annotation class TestMetadata(val value: String)
annotation class DisplayName(val value: String)

@Tag("JUnit5")
abstract class KGPBaseTest {
    open val defaultBuildOptions = BuildOptions()
}
class BuildOptions(val isolatedProjects: Boolean? = null)
fun BuildOptions.disableIsolatedProjectsBecauseOfJsAndWasmKT75899() = BuildOptions(isolatedProjects = false)
class GradleVersion
class TestProject
class BuildResult
fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit = {}): TestProject {
    val testProject = TestProject()
    testProject.test()
    return testProject
}
fun TestProject.build(vararg buildArguments: String, assertions: BuildResult.() -> Unit = {}) {
    BuildResult().assertions()
}
fun BuildResult.assertTasksExecuted(vararg taskPaths: String) {}
