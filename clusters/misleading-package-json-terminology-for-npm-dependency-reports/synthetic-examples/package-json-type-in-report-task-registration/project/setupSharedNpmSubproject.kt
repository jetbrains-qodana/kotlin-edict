package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.plugin.mpp.isMain
import org.jetbrains.kotlin.gradle.targets.KotlinTargetSideEffect
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmDependencyDeclaration
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmProject
import org.jetbrains.kotlin.gradle.targets.js.npm.packageJson
import org.jetbrains.kotlin.gradle.targets.js.webTargetVariant
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.npm.shared.KotlinSharedPackageJsonTask.Companion.sharedPackageJsonTaskName
import org.jetbrains.kotlin.gradle.tasks.locateOrRegisterTask
import java.io.File

internal val SetupCompilationDependenciesSideEffect = KotlinTargetSideEffect { target ->
    if (target !is KotlinJsIrTarget) return@KotlinTargetSideEffect
    if (target.wasmTargetType == KotlinWasmTargetType.WASI) return@KotlinTargetSideEffect

    val project = target.project
    val platform = target.webTargetVariant(jsVariant = JsPlatformDisambiguator, wasmVariant = WasmPlatformDisambiguator)
    val platformDirectoryName = platform.platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform

    val sharedPackageJsonTask = project.locateOrRegisterTask<KotlinSharedPackageJsonTask>(platform.sharedPackageJsonTaskName) { task ->
        task.outputDirectory.set(project.layout.buildDirectory.dir("kotlin-npm/$platformDirectoryName/shared-package-json"))
    }
    val outgoingForDependents = project.maybeCreatePackageJsonForDependents(target, platform)
    val outgoingForRoot = project.maybeCreatePackageJsonsForRoot(platform)
    target.compilations.all { compilation ->
        val dependencyArtifacts = project.createPackageJsonsFromDependenciesResolver(compilation)
        sharedPackageJsonTask.configure { task ->
            task.compilations.add(project.compilationPackageJsonInputs(compilation, dependencyArtifacts, platform))
        }
        val reportFile = sharedPackageJsonTask.flatMap { task ->
            task.outputDirectory.file(compilation.outputModuleName.map { "$it/${NpmProject.PACKAGE_JSON}" })
        }
        project.artifacts.add(outgoingForRoot.name, reportFile)
        if (compilation.isMain()) {
            project.artifacts.add(outgoingForDependents.name, reportFile)
        }
    }
}

@CacheableTask
internal abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    @get:Nested
    abstract val compilations: ListProperty<CompilationPackageJsonInputs>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val outputDirectory = outputDirectory.get().asFile
        compilations.get().forEach { compilation ->
            val moduleName = compilation.moduleName.get()
            val direct = compilation.directDependencies.get()
            val others = compilation.toolDependencies.get() + compilation.transitiveArtifacts.files.flatMap { it.collectNpmDependencies() }
            packageJson(
                name = moduleName,
                version = compilation.packageVersion.get(),
                main = compilation.main.get(),
                types = compilation.types.orNull,
                npmDependencies = dependencyDeclarations(direct, others, moduleName),
                packageJsonHandlers = emptyList(),
            ).saveTo(outputDirectory.resolve(moduleName).resolve(NpmProject.PACKAGE_JSON))
        }
    }

    companion object {
        internal val HasPlatformDisambiguator.sharedPackageJsonTaskName: String
            get() = extensionName("sharedPackageJson")
    }
}

internal abstract class CompilationPackageJsonInputs {
    @get:Input
    abstract val moduleName: Property<String>
    @get:Input
    abstract val packageVersion: Property<String>
    @get:Input
    abstract val main: Property<String>
    @get:Input
    @get:Optional
    abstract val types: Property<String>
    @get:Input
    abstract val directDependencies: SetProperty<DefaultKotlinNpmDependency>
    @get:Input
    abstract val toolDependencies: SetProperty<DefaultKotlinNpmDependency>
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val transitiveArtifacts: ConfigurableFileCollection
}

@ExperimentalKotlinGradlePluginApi
interface KotlinNpmDependency {
    val name: String
    val version: String
    val scope: Scope
    enum class Scope { NORMAL, DEV, OPTIONAL, PEER }
}

internal data class DefaultKotlinNpmDependency(
    override val name: String,
    override val version: String,
    override val scope: KotlinNpmDependency.Scope,
) : KotlinNpmDependency, java.io.Serializable

private fun File.collectNpmDependencies(): Collection<KotlinNpmDependency> = error("stub")
private fun dependencyDeclarations(direct: Collection<DefaultKotlinNpmDependency>, others: Collection<KotlinNpmDependency>, moduleName: String): Collection<NpmDependencyDeclaration> = error("stub")
private fun Project.maybeCreatePackageJsonForDependents(target: KotlinJsIrTarget, platform: HasPlatformDisambiguator): Configuration = error("stub")
private fun Project.maybeCreatePackageJsonsForRoot(platform: HasPlatformDisambiguator): Configuration = error("stub")
private fun Project.createPackageJsonsFromDependenciesResolver(compilation: KotlinJsIrCompilation): Configuration = error("stub")
private fun Project.compilationPackageJsonInputs(compilation: KotlinJsIrCompilation, dependencyArtifacts: Configuration, platform: HasPlatformDisambiguator): CompilationPackageJsonInputs = error("stub")
