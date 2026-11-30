@file:Suppress("DEPRECATION_ERROR")

package org.jetbrains.kotlin.cli.jvm.compiler

import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment.Companion.configureProjectEnvironment

object JvmFrontendPipelinePhase {
    fun createProjectEnvironment(
        configuration: CompilerConfiguration,
        parentDisposable: Disposable,
        configFiles: EnvironmentConfigFiles,
    ): VfsBasedProjectEnvironment {
        setupIdeaStandaloneExecution()

        @OptIn(K1Deprecation::class)
        val appEnv = KotlinCoreEnvironment.getOrCreateApplicationEnvironment(parentDisposable, configuration)
        val projectEnvironment = KotlinCoreEnvironment.ProjectEnvironment(parentDisposable, appEnv, configuration)

        @OptIn(K1Deprecation::class)
        projectEnvironment.configureProjectEnvironment(configuration, configFiles)

        return TODO()
    }
}

@RequiresOptIn(
    message = "This declaration is part of K1 API, which is planned to be deprecated and reworked.",
    level = RequiresOptIn.Level.ERROR,
)
annotation class K1Deprecation

@OptIn(K1Deprecation::class)
class KotlinCoreEnvironment private constructor(
    val projectEnvironment: ProjectEnvironment,
    val configuration: CompilerConfiguration,
    configFiles: EnvironmentConfigFiles,
) {
    class ProjectEnvironment(
        disposable: Disposable,
        applicationEnvironment: KotlinCoreApplicationEnvironment,
        configuration: CompilerConfiguration,
    ) : KotlinCoreProjectEnvironment(disposable, applicationEnvironment)

    companion object {
        @K1Deprecation
        fun getOrCreateApplicationEnvironment(
            projectDisposable: Disposable,
            configuration: CompilerConfiguration,
        ): KotlinCoreApplicationEnvironment = TODO()

        @K1Deprecation
        fun getOrCreateApplicationEnvironment(
            projectDisposable: Disposable,
            configuration: CompilerConfiguration,
            environmentMode: KotlinCoreApplicationEnvironmentMode,
        ): KotlinCoreApplicationEnvironment = TODO()

        @JvmStatic
        @K1Deprecation
        fun ProjectEnvironment.configureProjectEnvironment(
            configuration: CompilerConfiguration,
            configFiles: EnvironmentConfigFiles,
        ) {}
    }
}

class CompilerConfiguration
interface Disposable
enum class EnvironmentConfigFiles { JVM_CONFIG_FILES, JS_CONFIG_FILES, NATIVE_CONFIG_FILES, WASM_CONFIG_FILES, METADATA_CONFIG_FILES }
class KotlinCoreApplicationEnvironment private constructor()
sealed interface KotlinCoreApplicationEnvironmentMode
open class KotlinCoreProjectEnvironment(disposable: Disposable, applicationEnvironment: KotlinCoreApplicationEnvironment)
open class VfsBasedProjectEnvironment
fun setupIdeaStandaloneExecution() {}
