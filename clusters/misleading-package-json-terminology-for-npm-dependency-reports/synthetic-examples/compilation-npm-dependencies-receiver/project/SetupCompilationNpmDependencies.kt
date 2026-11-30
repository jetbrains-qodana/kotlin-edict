@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)

package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.type.ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE
import org.gradle.api.attributes.Usage
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.plugin.usageByName
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import java.io.Serializable

private fun CompilationNpmDependencies.configure(
    project: Project,
    compilation: KotlinJsIrCompilation,
    npmRuntimeDependenciesResolver: Configuration,
    platform: HasPlatformDisambiguator,
) {
    moduleName.convention(compilation.outputModuleName)
    directUserDependencies.convention(project.provider { collectDirectDeclaredNpmDependencies(compilation, npmRuntimeDependenciesResolver) })
    npmToolingDependencies.convention(project.provider { project.collectDevNpmDependencies(compilation) })
    dependencyReports.from(project.npmRuntimeDependenciesReports(npmRuntimeDependenciesResolver, platform))
}

internal abstract class CompilationNpmDependencies {
    @get:Input
    abstract val moduleName: Property<String>

    @get:Input
    abstract val directUserDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:Input
    abstract val npmToolingDependencies: SetProperty<DefaultKotlinNpmDependency>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val dependencyReports: ConfigurableFileCollection
}

@CacheableTask
internal abstract class KotlinNpmDependencyReportTask : DefaultTask() {
    @get:Input
    abstract val target: Property<String>

    @get:Nested
    abstract val compilation: CompilationNpmDependencies

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun generate() {
        val dependencies = compilation.directUserDependencies.get() +
                compilation.npmToolingDependencies.get() +
                compilation.dependencyReports.files.flatMap { readNpmDependencyReport(it).npmDependencies() }
        dependencies.toNpmDependencyReport(target.get(), compilation.moduleName.get())
            .writeTo(outputFile.get().asFile)
    }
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
) : KotlinNpmDependency, Serializable {
    override fun toString(): String = "$name@$version"
}

private fun collectDirectDeclaredNpmDependencies(
    compilation: KotlinJsIrCompilation,
    npmRuntimeDependenciesResolver: Configuration,
): Set<DefaultKotlinNpmDependency> = TODO()

private fun Project.collectDevNpmDependencies(compilation: KotlinJsIrCompilation): Set<DefaultKotlinNpmDependency> = TODO()

private val HasPlatformDisambiguator.npmRuntimeDependenciesUsageName: String
    get() = TODO()

private fun Project.npmRuntimeDependenciesReports(resolver: Configuration, platform: HasPlatformDisambiguator): FileCollection =
    resolver.incoming.artifactView { view ->
        view.attributes { attributes ->
            attributes.attribute(Usage.USAGE_ATTRIBUTE, usageByName(platform.npmRuntimeDependenciesUsageName))
            attributes.attribute(ARTIFACT_TYPE_ATTRIBUTE, "kotlin-npm-dependency-report")
        }
    }.files

private fun NpmDependencyReport.npmDependencies(): List<KotlinNpmDependency> = TODO()

private fun Collection<KotlinNpmDependency>.toNpmDependencyReport(target: String, compilation: String): NpmDependencyReport = TODO()
