package org.jetbrains.kotlin.gradle.native

import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import org.gradle.util.GradleVersion
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinNativeSettingsDsl
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.jetbrains.kotlin.internal.compilerRunner.native.parallelismLimitServiceName
import kotlin.test.assertEquals

@NativeGradlePluginTests
@OptIn(ExperimentalKotlinGradlePluginApi::class)
class KotlinNativeSettingsDslIT : KGPBaseTest() {
    @GradleTest
    fun testRegistersLinkService(gradleVersion: GradleVersion) {
        project("empty", gradleVersion) {
            applySettingsDsl()
            applyLinuxExecutable()
            assertEquals(true, isLinkServiceRegistered())
        }
    }

    private fun TestProject.applySettingsDsl() {
        addEcosystemPluginToBuildScriptCompilationClasspath()
        settingsBuildScriptInjection {
            settings.plugins.apply("org.jetbrains.kotlin.ecosystem")
            settings.extensions.getByType(KotlinEcosystemExtension::class.java).native.linkMaxWorkers.set(4)
        }
    }

    private fun TestProject.applyLinuxExecutable() {
        buildScriptInjection {
            project.applyMultiplatform {
                linuxX64 { binaries.executable() }
            }
        }
    }

    private fun TestProject.isLinkServiceRegistered(): Boolean =
        buildScriptReturn {
            project.gradle.sharedServices.registrations
                .findByName(parallelismLimitServiceName(KotlinNativeLink::class.java)) != null
        }.buildAndReturn("linkDebugExecutableLinuxX64", "--dry-run")
}

@Target(AnnotationTarget.CLASS)
annotation class NativeGradlePluginTests

@Target(AnnotationTarget.FUNCTION)
annotation class GradleTest

interface KotlinEcosystemExtension {
    @ExperimentalKotlinGradlePluginApi
    val native: KotlinNativeSettingsDsl
}

abstract class KGPBaseTest

class TestProject

class BuildScriptContext(val project: Project)

class SettingsScriptContext(val settings: Settings)

fun KGPBaseTest.project(projectName: String, gradleVersion: GradleVersion, test: TestProject.() -> Unit): TestProject =
    error("External Gradle TestKit fixture")

fun TestProject.addEcosystemPluginToBuildScriptCompilationClasspath(): Unit = error("External settings setup")

fun TestProject.settingsBuildScriptInjection(code: SettingsScriptContext.() -> Unit): Unit = error("External settings injection")

fun TestProject.buildScriptInjection(code: BuildScriptContext.() -> Unit): Unit = error("External build script injection")

fun <Result : Any> TestProject.buildScriptReturn(code: BuildScriptContext.() -> Result): BuildScriptResult<Result> =
    error("External build result injection")

class BuildScriptResult<Result> {
    fun buildAndReturn(vararg buildArguments: String): Result = error("External Gradle invocation")
}

fun Project.applyMultiplatform(configure: KotlinMultiplatformExtension.() -> Unit) {
    plugins.apply("org.jetbrains.kotlin.multiplatform")
    (extensions.getByName("kotlin") as KotlinMultiplatformExtension).configure()
}
