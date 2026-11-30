@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)

package org.jetbrains.kotlin.gradle.targets.web.npm.shared.example

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.type.ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.plugin.categoryByName
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinUsages
import org.jetbrains.kotlin.gradle.plugin.mpp.disambiguateName
import org.jetbrains.kotlin.gradle.plugin.mpp.isMain
import org.jetbrains.kotlin.gradle.plugin.sources.KotlinDependencyScope.API_SCOPE
import org.jetbrains.kotlin.gradle.plugin.sources.KotlinDependencyScope.IMPLEMENTATION_SCOPE
import org.jetbrains.kotlin.gradle.plugin.sources.KotlinDependencyScope.RUNTIME_ONLY_SCOPE
import org.jetbrains.kotlin.gradle.plugin.sources.compilationDependencyConfigurationByScope
import org.jetbrains.kotlin.gradle.plugin.usageByName
import org.jetbrains.kotlin.gradle.plugin.usesPlatformOf
import org.jetbrains.kotlin.gradle.targets.KotlinTargetSideEffect
import org.jetbrains.kotlin.gradle.targets.js.KotlinWasmTargetType
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.js.webTargetVariant
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.tasks.registerTask
import org.jetbrains.kotlin.gradle.utils.createResolvable
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.jetbrains.kotlin.gradle.utils.setInvisibleIfSupported
import java.io.Serializable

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
        val npmRuntimeDependenciesResolver = project.createNpmRuntimeDependenciesResolver(compilation)
        val reportTask = project.registerTask<KotlinNpmDependencyReportTask>(compilation.npmDependenciesReportTaskName) { task ->
            task.description = "Collects the npm dependencies of $compilation."
            task.target.convention(platformDirectoryName)
            task.compilation.configure(project, compilation, npmRuntimeDependenciesResolver, platform)
            task.outputFile.convention(
                project.layout.buildDirectory.file(
                    compilation.outputModuleName.map { "kotlin-npm/$platformDirectoryName/npm-dep-reports/$it/$NPM_DEPENDENCY_REPORT_FILE_NAME" }
                )
            )
        }

        val reportFile = reportTask.flatMap { it.outputFile }
        npmDependenciesReport.outgoing.artifact(reportFile)
        if (compilation.isMain()) {
            project.createNpmRuntimeDependenciesVariant(target, platform, reportFile)
        }
    }
}

private val KotlinJsIrCompilation.npmDependenciesReportTaskName: String
    get() = disambiguateName("npmDependenciesReport")

internal val KotlinJsIrCompilation.npmRuntimeDependenciesResolverConfigurationName: String
    get() = disambiguateName("npmRuntimeDependenciesResolver")

internal fun Project.createNpmRuntimeDependenciesResolver(compilation: KotlinJsIrCompilation): Configuration =
    configurations.createResolvable(compilation.npmRuntimeDependenciesResolverConfigurationName) {
        setInvisibleIfSupported()
        description = "Resolves the runtime dependencies of $compilation to collect their npm dependencies."
        usesPlatformOf(compilation.target)
        attributes.attribute(Usage.USAGE_ATTRIBUTE, KotlinUsages.consumerRuntimeUsage(compilation.target))
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, categoryByName(Category.LIBRARY))
        listOf(API_SCOPE, IMPLEMENTATION_SCOPE, RUNTIME_ONLY_SCOPE).forEach { scope ->
            extendsFrom(compilationDependencyConfigurationByScope(compilation, scope))
        }
    }

private fun CompilationNpmDependencies.configure(
    project: Project,
    compilation: KotlinJsIrCompilation,
    npmRuntimeDependenciesResolver: Configuration,
    platform: HasPlatformDisambiguator,
) {
    directUserDependencies.convention(project.provider { collectDirectDeclaredNpmDependencies(compilation, npmRuntimeDependenciesResolver) })
    dependencyReports.from(project.npmRuntimeDependenciesReports(npmRuntimeDependenciesResolver, platform))
}

internal val HasPlatformDisambiguator.platformName: String
    get() = platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform

internal val HasPlatformDisambiguator.npmRuntimeDependenciesUsageName: String
    get() = lowerCamelCaseName("kotlin", "npmRuntimeDependencies", platformName)

internal const val NPM_DEPENDENCY_REPORT_ARTIFACT_TYPE = "kotlin-npm-dependency-report"
internal const val NPM_DEPENDENCY_REPORT_FILE_NAME = "npm-dep-report.json"

internal fun Project.npmRuntimeDependenciesReports(resolver: Configuration, platform: HasPlatformDisambiguator): FileCollection =
    resolver.incoming.artifactView { view ->
        view.attributes { attributes ->
            attributes.attribute(Usage.USAGE_ATTRIBUTE, usageByName(platform.npmRuntimeDependenciesUsageName))
            attributes.attribute(ARTIFACT_TYPE_ATTRIBUTE, NPM_DEPENDENCY_REPORT_ARTIFACT_TYPE)
        }
    }.files

private fun collectDirectDeclaredNpmDependencies(
    compilation: KotlinJsIrCompilation,
    npmRuntimeDependenciesResolver: Configuration,
): Set<DefaultKotlinNpmDependency> = TODO()

internal fun Project.maybeCreateNpmDependenciesReport(platform: HasPlatformDisambiguator): Configuration = TODO()

internal fun Project.createNpmRuntimeDependenciesVariant(
    target: KotlinJsIrTarget,
    platform: HasPlatformDisambiguator,
    report: Provider<RegularFile>,
): Unit = TODO()

@CacheableTask
internal abstract class KotlinNpmDependencyReportTask : DefaultTask() {
    @get:Input
    abstract val target: Property<String>

    @get:Nested
    abstract val compilation: CompilationNpmDependencies

    @get:OutputFile
    abstract val outputFile: RegularFileProperty
}

internal abstract class CompilationNpmDependencies {
    @get:Input
    abstract val directUserDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val dependencyReports: ConfigurableFileCollection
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
) : KotlinNpmDependency, Serializable
