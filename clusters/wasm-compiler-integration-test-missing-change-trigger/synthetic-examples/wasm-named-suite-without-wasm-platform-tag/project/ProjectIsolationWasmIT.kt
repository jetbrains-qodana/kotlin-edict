package org.jetbrains.kotlin.gradle.edictreview

@MppGradlePluginTests
@MustRunOnChangesInGradle
class ProjectIsolationWasmIT : KGPBaseTest() {
    @GradleTest
    fun checksProjectIsolation() = Unit
}

@Tag("MppKGP")
annotation class MppGradlePluginTests

@Tag("contract:Gradle")
annotation class MustRunOnChangesInGradle

@Retention(AnnotationRetention.RUNTIME)
@Repeatable
annotation class Tag(val value: String)

annotation class GradleTest
abstract class KGPBaseTest
