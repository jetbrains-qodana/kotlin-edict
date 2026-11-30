@file:Suppress("TYPEALIAS_EXPANSION_DEPRECATION")

package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.jetbrains.kotlin.gradle.plugin.categoryByName
import org.jetbrains.kotlin.gradle.plugin.mpp.disambiguateName
import org.jetbrains.kotlin.gradle.plugin.usageByName
import org.jetbrains.kotlin.gradle.targets.KotlinTargetSideEffect
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.js.webTargetVariant
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.tasks.registerTask
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.jetbrains.kotlin.gradle.utils.maybeCreateConsumable

internal val SetupNpmDependencyReportSideEffect = KotlinTargetSideEffect { target ->
    if (target !is KotlinJsIrTarget) return@KotlinTargetSideEffect
    if (target.wasmTargetType == KotlinWasmTargetType.WASI) return@KotlinTargetSideEffect

    val project = target.project
    val platform = target.webTargetVariant(
        jsVariant = JsPlatformDisambiguator,
        wasmVariant = WasmPlatformDisambiguator,
    )
    val platformDirectoryName = platform.platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform
    val npmDependenciesReport = project.maybeCreateNpmDependenciesReport(platform)

    target.compilations.all { compilation ->
        val reportTask = project.registerTask<KotlinNpmDependencyReportTask>(compilation.npmDependenciesReportTaskName) { task ->
            task.description = "Collects the npm dependencies of $compilation."
            task.target.convention(platformDirectoryName)
            task.compilation.moduleName.convention(compilation.outputModuleName)
            task.outputFile.convention(
                project.layout.buildDirectory.file(
                    compilation.outputModuleName.map { "kotlin-npm/$platformDirectoryName/npm-dep-reports/$it/$NPM_DEPENDENCY_REPORT_FILE_NAME" }
                )
            )
        }

        val reportFile = reportTask.flatMap { it.outputFile }
        npmDependenciesReport.outgoing.artifact(reportFile)
    }
}

private val KotlinJsIrCompilation.npmDependenciesReportTaskName: String
    get() = disambiguateName("npmDependenciesReport")

private fun Project.maybeCreateNpmDependenciesReport(platform: HasPlatformDisambiguator): Configuration {
    val platformName = platform.platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform
    val configurationName = lowerCamelCaseName("kotlin", "npmDependenciesReport", platformName)
    return configurations.maybeCreateConsumable(configurationName) {
        description = "npm dependency reports of this project for the shared-npm-project."
        attributes.attribute(Usage.USAGE_ATTRIBUTE, usageByName(configurationName))
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, categoryByName(Category.LIBRARY))
    }
}
