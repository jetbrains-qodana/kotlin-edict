package org.jetbrains.kotlin.gradle.edictreview

@MustRunOnChangesInGradle
class PackageManagerIT : KGPBaseTest() {
    @GradleTest
    @WasmJsGradlePluginTests
    @MustRunOnChangesInWasm
    fun writesWasmPackageLock() = Unit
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
