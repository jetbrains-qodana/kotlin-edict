package org.jetbrains.kotlin.gradle.js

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

abstract class GradleVersion

interface TestVersions {
    object Gradle {
        const val G_8_14 = "8.14.5"
        const val G_9_8 = "9.8.1"
        const val MIN_SUPPORTED = G_8_14
        const val MAX_SUPPORTED = G_9_8
    }
}

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class GradleTestVersions(
    val minVersion: String = TestVersions.Gradle.MIN_SUPPORTED,
    val maxVersion: String = TestVersions.Gradle.MAX_SUPPORTED,
    val additionalVersions: Array<String> = [],
)

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.ANNOTATION_CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class ParameterizedTest(val name: String, val allowZeroInvocations: Boolean)

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@GradleTestVersions
@ParameterizedTest(name = "{0}: {displayName}", allowZeroInvocations = true)
annotation class GradleTest

@MustRunOnChangesInGradle
@GradleTestVersions(minVersion = TestVersions.Gradle.MAX_SUPPORTED)
sealed class WasmNpmToolingDependenciesIT(
    private val packageManager: String,
) : KGPBaseTest() {
    class Npm : WasmNpmToolingDependenciesIT(packageManager = "npm")
    class Yarn : WasmNpmToolingDependenciesIT(packageManager = "yarn")

    @GradleTest
    @WasmJsGradlePluginTests // TODO Should remove `@MustRunOnChangesInWasm`. These tests are unaffected by Wasm compiler.
    fun `can override versions of Wasm npm tooling dependencies`(
        gradleVersion: GradleVersion,
    ) {
    }
}
