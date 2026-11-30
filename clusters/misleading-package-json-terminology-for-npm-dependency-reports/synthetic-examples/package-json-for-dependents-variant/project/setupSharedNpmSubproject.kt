package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.plugin.categoryByName
import org.jetbrains.kotlin.gradle.plugin.mpp.isMain
import org.jetbrains.kotlin.gradle.plugin.usageByName
import org.jetbrains.kotlin.gradle.targets.KotlinTargetSideEffect
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmProject
import org.jetbrains.kotlin.gradle.targets.js.webTargetVariant
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.jetbrains.kotlin.gradle.utils.maybeCreateConsumable
import org.jetbrains.kotlin.gradle.utils.setInvisibleIfSupported

internal val SetupCompilationDependenciesSideEffect = KotlinTargetSideEffect { target ->
    if (target !is KotlinJsIrTarget) return@KotlinTargetSideEffect
    if (target.wasmTargetType == KotlinWasmTargetType.WASI) return@KotlinTargetSideEffect

    val project = target.project
    val platform = target.webTargetVariant(jsVariant = JsPlatformDisambiguator, wasmVariant = WasmPlatformDisambiguator)
    val sharedPackageJsonTask = project.reportProducer(platform)
    val packageJsonForDependents = project.maybeCreatePackageJsonForDependents(target, platform)
    target.compilations.all { compilation ->
        val packageJsonFile = sharedPackageJsonTask.flatMap { task ->
            task.outputDirectory.file(compilation.outputModuleName.map { "$it/${NpmProject.PACKAGE_JSON}" })
        }
        if (compilation.isMain()) {
            project.artifacts.add(packageJsonForDependents.name, packageJsonFile)
        }
    }
}

internal fun Project.maybeCreatePackageJsonForDependents(
    target: KotlinJsIrTarget,
    platform: HasPlatformDisambiguator,
): Configuration = configurations.maybeCreateConsumable(target.npmSharedPackageJsonForDependentsConfigurationName) {
    setInvisibleIfSupported()
    description = "Shared package.json of the '${target.name}' target for dependent projects."
    attributes.attribute(Usage.USAGE_ATTRIBUTE, usageByName(platform.npmSharedPackageJsonForDependentsUsageName))
    attributes.attribute(Category.CATEGORY_ATTRIBUTE, categoryByName(Category.LIBRARY))
}

private val KotlinJsIrTarget.npmSharedPackageJsonForDependentsConfigurationName: String
    get() = lowerCamelCaseName(disambiguationClassifier, "npmSharedPackageJsonForDependents")

private val HasPlatformDisambiguator.npmSharedPackageJsonForDependentsUsageName: String
    get() = extensionName("npmSharedPackageJsonForDependents")

private abstract class KotlinSharedPackageJsonTask : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty
}

private fun Project.reportProducer(platform: HasPlatformDisambiguator): TaskProvider<KotlinSharedPackageJsonTask> = error("stub")
