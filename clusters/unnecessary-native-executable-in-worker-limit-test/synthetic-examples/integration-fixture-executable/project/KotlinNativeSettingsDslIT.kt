package org.jetbrains.kotlin.gradle.native

import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.initialization.Settings
import org.gradle.plugin.use.PluginDependenciesSpec
import org.gradle.plugin.use.PluginDependencySpec
import org.gradle.util.GradleVersion
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinNativeSettingsDsl
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.jetbrains.kotlin.internal.compilerRunner.native.parallelismLimitServiceName
import org.junit.jupiter.api.DisplayName
import kotlin.test.assertEquals

@DisplayName("Kotlin/Native max workers configured in the settings plugin")
@NativeGradlePluginTests
class KotlinNativeSettingsDslIT : KGPBaseTest() {
    private val configurationCacheBuildOptions = defaultBuildOptions.copy(configurationCache = BuildOptions.ConfigurationCacheValue.ENABLED)

    @DisplayName("Settings DSL values override Gradle properties, and Gradle properties apply to values the DSL does not set")
    @GradleTest
    fun testSettingsDslOverridesGradlePropertiesAndFallsBackForUnsetValues(gradleVersion: GradleVersion) {
        project("empty", gradleVersion, configurationCacheBuildOptions) {
            applySettingsDsl(linkMaxWorkers = 4)
            applyLinuxExecutable()

            assertEquals(
                listOf(1, 4),
                registeredMaxParallelUsages("-Pkotlin.native.compileMaxWorkers=1", "-Pkotlin.native.linkMaxWorkers=2"),
            )
        }
    }

    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    private fun TestProject.applySettingsDsl(linkMaxWorkers: Int) {
        addEcosystemPluginToBuildScriptCompilationClasspath()
        settingsBuildScriptInjection {
            settings.plugins.apply("org.jetbrains.kotlin.ecosystem")
            settings.extensions.getByType(KotlinEcosystemExtension::class.java).native.linkMaxWorkers.set(linkMaxWorkers)
        }
    }

    private fun TestProject.applyLinuxExecutable() {
        plugins {
            kotlin("multiplatform")
        }
        buildScriptInjection {
            project.applyMultiplatform {
                linuxX64 {
                    binaries.executable()
                }
            }
        }
    }

    private fun TestProject.registeredMaxParallelUsages(vararg gradleProperties: String): List<Int?> =
        buildScriptReturn {
            fun limit(taskType: Class<out Task>): Int? = project.gradle.sharedServices.registrations
                .findByName(parallelismLimitServiceName(taskType))
                ?.maxParallelUsages?.orNull
            listOf(limit(KotlinNativeCompile::class.java), limit(KotlinNativeLink::class.java))
        }.buildAndReturn("linkDebugExecutableLinuxX64", "--dry-run", *gradleProperties)
}

@Target(AnnotationTarget.CLASS)
annotation class NativeGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
annotation class GradleTest

interface KotlinEcosystemExtension {
    @ExperimentalKotlinGradlePluginApi
    val native: KotlinNativeSettingsDsl
}

abstract class KGPBaseTest {
    open val defaultBuildOptions = BuildOptions()
}

data class BuildOptions(val configurationCache: ConfigurationCacheValue = ConfigurationCacheValue.DISABLED) {
    enum class ConfigurationCacheValue { ENABLED, DISABLED }
}

open class GradleProject
class TestProject(val buildOptions: BuildOptions, val gradleVersion: GradleVersion) : GradleProject()

@DslMarker
annotation class BuildGradleKtsInjectionScope

@BuildGradleKtsInjectionScope
class GradleProjectBuildScriptInjectionContext(val project: Project)

@BuildGradleKtsInjectionScope
class GradleSettingsBuildScriptInjectionContext(val settings: Settings)

fun KGPBaseTest.project(
    projectName: String,
    gradleVersion: GradleVersion,
    buildOptions: BuildOptions = defaultBuildOptions,
    test: TestProject.() -> Unit = {},
): TestProject = error("External Gradle TestKit fixture")

fun GradleProject.plugins(build: PluginDependenciesSpec.() -> Unit): Unit =
    error("External plugin script injection")

fun PluginDependenciesSpec.kotlin(module: String): PluginDependencySpec = id("org.jetbrains.kotlin.$module")

fun TestProject.addEcosystemPluginToBuildScriptCompilationClasspath(): Unit =
    error("External test compilation classpath")

fun GradleProject.settingsBuildScriptInjection(code: GradleSettingsBuildScriptInjectionContext.() -> Unit): Unit =
    error("External settings script injection")

fun GradleProject.buildScriptInjection(code: GradleProjectBuildScriptInjectionContext.() -> Unit): Unit =
    error("External project script injection")

internal fun <Result : Any> TestProject.buildScriptReturn(
    returnFromProject: GradleProjectBuildScriptInjectionContext.() -> Result,
): ReturnFromBuildScriptAfterExecution<Result> = error("External build result injection")

class ReturnFromBuildScriptAfterExecution<Result>(val defaultEvaluationTask: String = "tasks") {
    fun buildAndReturn(vararg buildArguments: String = arrayOf(defaultEvaluationTask)): Result =
        error("External Gradle invocation")
}

fun Project.applyMultiplatform(configure: KotlinMultiplatformExtension.() -> Unit) {
    plugins.apply("org.jetbrains.kotlin.multiplatform")
    (extensions.getByName("kotlin") as KotlinMultiplatformExtension).configure()
}
