@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)

package org.jetbrains.kotlin.gradle.targets.web.npm.shared

import org.gradle.api.Project
import org.gradle.api.artifacts.ArtifactView
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.jetbrains.kotlin.gradle.npm.encodedVersionSpec
import org.jetbrains.kotlin.gradle.npm.npmDependenciesCollector
import org.jetbrains.kotlin.gradle.plugin.categoryByName
import org.jetbrains.kotlin.gradle.plugin.usageByName
import org.jetbrains.kotlin.gradle.targets.js.NpmPackageVersion
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.npm.RequiresNpmDependenciesTask
import org.jetbrains.kotlin.gradle.targets.js.npm.npmProject
import org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.utils.getAttributeSafely
import org.jetbrains.kotlin.gradle.utils.withType
import java.io.Serializable
import org.jetbrains.kotlin.gradle.npm.KotlinNpmDependency as CollectedNpmDependency

private fun Project.compilationPackageJsonInputs(
    compilation: KotlinJsIrCompilation,
    packageJsonsFromDependencies: Configuration,
    platform: HasPlatformDisambiguator,
): CompilationPackageJsonInputs = objects.newInstance(CompilationPackageJsonInputs::class.java).apply {
    val npmProject = compilation.npmProject
    moduleName.set(compilation.outputModuleName)
    packageVersion.set(version.toString())
    main.set(npmProject.main)
    types.set(npmProject.typesFilePath)
    directDependencies.set(provider { collectDirectDeclaredNpmDependencies(compilation) })
    toolDependencies.set(provider { collectDevNpmDependencies(compilation) })
    transitiveArtifacts.from(sharedPackageJsonArtifacts(packageJsonsFromDependencies, platform))
}

private fun collectDirectDeclaredNpmDependencies(compilation: KotlinJsIrCompilation): Set<DefaultKotlinNpmDependency> =
    (compilation.allAssociatedCompilations + compilation)
        .flatMap { it.allKotlinSourceSets }
        .flatMapTo(mutableSetOf()) { sourceSet ->
            sourceSet.npmDependenciesCollector.npmDependencies.get().map { it.toLegacyDependency() }
        }

private fun CollectedNpmDependency.toLegacyDependency(): DefaultKotlinNpmDependency =
    DefaultKotlinNpmDependency(
        name = name,
        version = encodedVersionSpec().get(),
        scope = KotlinNpmDependency.Scope.valueOf(dependencyType.name),
    )

private fun Project.collectDevNpmDependencies(compilation: KotlinJsIrCompilation): Set<DefaultKotlinNpmDependency> =
    tasks.withType<RequiresNpmDependenciesTask>()
        .filter { task ->
            task.enabled &&
                    task.compilation.disambiguatedName == compilation.disambiguatedName &&
                    !(task is KotlinJsTest && task.testFramework == null)
        }
        .flatMap { it.requiredNpmDependencies }
        .filterIsInstance<NpmPackageVersion>()
        .mapTo(mutableSetOf()) { DefaultKotlinNpmDependency(it.name, it.version, KotlinNpmDependency.Scope.DEV) }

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

@org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
interface KotlinNpmDependency {
    val name: String
    val version: String
    val scope: Scope

    enum class Scope {
        NORMAL,
        DEV,
        OPTIONAL,
        PEER
    }
}

internal data class DefaultKotlinNpmDependency(
    override val name: String,
    override val version: String,
    override val scope: KotlinNpmDependency.Scope,
) : KotlinNpmDependency, Serializable {
    override fun toString(): String = "$name@$version"
}

internal val HasPlatformDisambiguator.npmSharedPackageJsonForDependentsUsageName: String
    get() = extensionName("npmSharedPackageJsonForDependents")

private fun Project.sharedPackageJsonAttributes(attributes: AttributeContainer, usageName: String) {
    attributes.attribute(Usage.USAGE_ATTRIBUTE, usageByName(usageName))
    attributes.attribute(Category.CATEGORY_ATTRIBUTE, categoryByName(Category.LIBRARY))
}

internal fun Project.sharedPackageJsonArtifacts(resolver: Configuration, platform: HasPlatformDisambiguator): FileCollection {
    val projectView = resolver.incoming.artifactView { view ->
        view.withVariantReselection()
        view.componentFilter { it is ProjectComponentIdentifier }
        view.attributes { attributes ->
            sharedPackageJsonAttributes(attributes, platform.npmSharedPackageJsonForDependentsUsageName)
        }
        view.lenient(true)
    }
    val moduleView = resolver.incoming.artifactView { view ->
        view.componentFilter { it is ModuleComponentIdentifier }
        view.lenient(true)
    }
    return files(
        projectView.npmSharedPackageJsonForDependentsFiles(platform.npmSharedPackageJsonForDependentsUsageName),
        moduleView.files,
    )
}

private fun ArtifactView.npmSharedPackageJsonForDependentsFiles(usageName: String) = artifacts.resolvedArtifacts
    .map { artifacts -> artifacts.filter { it.variant.attributes.getAttributeSafely(Usage.USAGE_ATTRIBUTE) == usageName }.map { it.file } }
