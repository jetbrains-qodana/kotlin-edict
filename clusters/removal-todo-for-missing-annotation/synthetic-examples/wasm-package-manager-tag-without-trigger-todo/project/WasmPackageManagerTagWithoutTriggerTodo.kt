package org.jetbrains.kotlin.gradle

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Repeatable
annotation class Tag(val value: String)

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Tag("contract:Wasm")
annotation class MustRunOnChangesInWasm

@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@Tag("WasmKGP")
@Tag("WasmJsKGP")
@MustRunOnChangesInWasm
annotation class WasmJsGradlePluginTests

@Tag("JUnit5")
abstract class KGPBaseTest

@MustRunOnChangesInGradle
@WasmJsGradlePluginTests
abstract class WasmPackageManagerGradlePluginIT : KGPBaseTest()
