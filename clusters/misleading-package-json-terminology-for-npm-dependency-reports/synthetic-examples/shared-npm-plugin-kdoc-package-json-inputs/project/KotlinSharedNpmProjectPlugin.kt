package org.jetbrains.kotlin.gradle.targets.web.npm

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.tasks.registerTask
import org.jetbrains.kotlin.gradle.utils.createDependencyScope
import org.jetbrains.kotlin.gradle.utils.createResolvable
import org.jetbrains.kotlin.gradle.utils.lowerCamelCaseName
import org.gradle.api.attributes.Usage
import org.jetbrains.kotlin.gradle.plugin.usageByName

/**
 * Creates one shared npm project per platform, JS and WasmJS independently, from the
 * package.json files of the projects declared on the `kotlinJsNpmSharedDependencies` and
 * `kotlinWasmNpmSharedDependencies` configurations. Must be applied to the root project.
 */
@ExperimentalKotlinGradlePluginApi
class KotlinSharedNpmProjectPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        check(project.path == Project.PATH_SEPARATOR) {
            "${this::class.simpleName} can only be applied to the root project of a build, but was applied to '${project.path}'."
        }
        setupSharedNpmProject(project, JsPlatformDisambiguator, rootDirectoryName = JsPlatformDisambiguator.jsPlatform)
        setupSharedNpmProject(project, WasmPlatformDisambiguator, rootDirectoryName = WasmPlatformDisambiguator.platformDisambiguator)
    }
}

private val HasPlatformDisambiguator.platformName: String
    get() = platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform

private val HasPlatformDisambiguator.npmSharedDependenciesConfigurationName: String
    get() = lowerCamelCaseName("kotlin", platformName, "npmSharedDependencies")

private fun setupSharedNpmProject(project: Project, platform: HasPlatformDisambiguator, rootDirectoryName: String) {
    val npmDependenciesReportResolver = project.createNpmDependenciesReportResolver(platform)
    val taskName = lowerCamelCaseName("kotlin", platform.platformName, "setupSharedNpmProject")
    project.registerTask<KotlinSetupSharedNpmProjectTask>(taskName) { task ->
        task.description =
            "Assembles the '$rootDirectoryName' shared npm project from the projects declared on '${platform.npmSharedDependenciesConfigurationName}'"
        task.reportFiles.from(npmDependenciesReportResolver.incoming.artifactView { it.lenient(true) }.files)
    }
}

private fun Project.createNpmDependenciesReportResolver(platform: HasPlatformDisambiguator): org.gradle.api.artifacts.Configuration {
    val sharedDependencies = configurations.createDependencyScope(platform.npmSharedDependenciesConfigurationName) {}
    val resolverName = lowerCamelCaseName("kotlin", "npmDependenciesReport", platform.platformName, "resolver")
    return configurations.createResolvable(resolverName) {
        extendsFrom(sharedDependencies.get())
        attributes.attribute(Usage.USAGE_ATTRIBUTE, usageByName("kotlinNpmDependenciesReport"))
    }
}

@org.gradle.api.tasks.CacheableTask
internal abstract class KotlinSetupSharedNpmProjectTask : DefaultTask() {
    @get:org.gradle.api.tasks.InputFiles
    @get:org.gradle.work.NormalizeLineEndings
    @get:org.gradle.api.tasks.PathSensitive(org.gradle.api.tasks.PathSensitivity.NONE)
    abstract val reportFiles: ConfigurableFileCollection
}
