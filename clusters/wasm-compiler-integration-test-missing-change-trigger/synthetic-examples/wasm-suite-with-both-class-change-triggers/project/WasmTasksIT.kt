package org.jetbrains.kotlin.gradle.edictreview

@WasmJsGradlePluginTests
@MustRunOnChangesInGradle
@MustRunOnChangesInWasm
class WasmTasksIT : KGPBaseTest() {
    @GradleTest
    fun buildsWasmDistribution() = Unit
}

@Tag("WasmJsKGP")
annotation class WasmJsGradlePluginTests

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:Wasm")
annotation class MustRunOnChangesInWasm

@Retention(AnnotationRetention.RUNTIME)
@Repeatable
annotation class Tag(val value: String)

annotation class GradleTest
abstract class KGPBaseTest
