package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputDirectory
import org.jetbrains.kotlin.gradle.plugin.mpp.isMain
import org.jetbrains.kotlin.gradle.targets.KotlinTargetSideEffect
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmProject
import org.jetbrains.kotlin.gradle.targets.js.webTargetVariant
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.npm.shared.KotlinSharedPackageJsonTask.Companion.sharedPackageJsonTaskName
import org.jetbrains.kotlin.gradle.tasks.locateOrRegisterTask
internal val SetupSharedPackageJsonSideEffect = KotlinTargetSideEffect { target ->
    if (target !is KotlinJsIrTarget) return@KotlinTargetSideEffect
    if (target.wasmTargetType == KotlinWasmTargetType.WASI) return@KotlinTargetSideEffect

    val project = target.project
    val platform = target.webTargetVariant(jsVariant = JsPlatformDisambiguator, wasmVariant = WasmPlatformDisambiguator)
    val platformDirectoryName = platform.platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform

    val sharedPackageJsonTask = project.locateOrRegisterTask<KotlinSharedPackageJsonTask>(platform.sharedPackageJsonTaskName) { task ->
        task.description = "Collects the npm dependencies of the '$platformDirectoryName' compilations into one package.json per compilation."
        task.outputDirectory.set(project.layout.buildDirectory.dir("kotlin-npm/$platformDirectoryName/shared-package-json"))
    }

    val packageJsonForDependents = project.maybeCreatePackageJsonForDependents(target, platform)
    val packageJsonsForRoot = project.maybeCreatePackageJsonsForRoot(platform)

    target.compilations.all { compilation ->
        val packageJsonsFromDependencies = project.createPackageJsonsFromDependenciesResolver(compilation)
        sharedPackageJsonTask.configure { task ->
            task.compilations.add(project.compilationPackageJsonInputs(compilation, packageJsonsFromDependencies, platform))
        }
        val packageJsonFile = sharedPackageJsonTask.flatMap { task ->
            task.outputDirectory.file(compilation.outputModuleName.map { "$it/${NpmProject.PACKAGE_JSON}" })
        }
        project.artifacts.add(packageJsonsForRoot.name, packageJsonFile)
        if (compilation.isMain()) {
            project.artifacts.add(packageJsonForDependents.name, packageJsonFile)
        }
    }
}

@CacheableTask
internal abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    @get:Nested
    abstract val compilations: ListProperty<CompilationPackageJsonInputs>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    companion object {
        internal val HasPlatformDisambiguator.sharedPackageJsonTaskName: String
            get() = extensionName("sharedPackageJson")
    }
}

internal abstract class CompilationPackageJsonInputs

private fun Project.maybeCreatePackageJsonForDependents(target: KotlinJsIrTarget, platform: HasPlatformDisambiguator): Configuration = error("stub")
private fun Project.maybeCreatePackageJsonsForRoot(platform: HasPlatformDisambiguator): Configuration = error("stub")
private fun Project.createPackageJsonsFromDependenciesResolver(compilation: KotlinJsIrCompilation): Configuration = error("stub")
private fun Project.compilationPackageJsonInputs(compilation: KotlinJsIrCompilation, packageJsonsFromDependencies: Configuration, platform: HasPlatformDisambiguator): CompilationPackageJsonInputs = error("stub")