package org.jetbrains.kotlin.gradle.targets.web.npm

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.ProjectLayout
import org.gradle.api.provider.ProviderFactory
import org.jetbrains.kotlin.gradle.DelicateKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.DelicateKotlinGradlePluginApiKind.REQUIRES_KNOWLEDGE
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import javax.inject.Inject

/**
 * Creates one shared npm project per platform, JS and WasmJS independently,
 * used to resolve the npm dependencies declared in the subprojects.
 */
@ExperimentalKotlinGradlePluginApi
@DelicateKotlinGradlePluginApi(REQUIRES_KNOWLEDGE)
abstract class KotlinSharedNpmProjectPlugin
@Inject
internal constructor(
    private val providers: ProviderFactory,
    private val layout: ProjectLayout,
) : Plugin<Project> {
    override fun apply(project: Project) {
        listOf(JsPlatformDisambiguator, WasmPlatformDisambiguator).forEach { disambiguator ->
            setupSharedNpmProject(project, disambiguator)
        }
    }

    private fun setupSharedNpmProject(project: Project, platform: HasPlatformDisambiguator) {
        val npmDependenciesReportResolver = project.createNpmDependenciesReportResolver(platform)
        val setupSharedNpmProjectTaskName = "kotlin${platform.platformName.replaceFirstChar { it.uppercaseChar() }}SetupSharedNpmProject"
        project.registerTask<KotlinSetupSharedNpmProjectTask>(setupSharedNpmProjectTaskName) { task ->
            task.reportFiles.from(
                npmDependenciesReportResolver.incoming.artifactView { it.lenient(true) }.files
            )
        }
    }
}

private interface HasPlatformDisambiguator {
    val platformDisambiguator: String?
}

private object JsPlatformDisambiguator : HasPlatformDisambiguator {
    override val platformDisambiguator: String? = null
    const val jsPlatform = "js"
}

private object WasmPlatformDisambiguator : HasPlatformDisambiguator {
    override val platformDisambiguator: String = "wasmJs"
}

private val HasPlatformDisambiguator.platformName: String
    get() = platformDisambiguator ?: JsPlatformDisambiguator.jsPlatform

private fun Project.createNpmDependenciesReportResolver(platform: HasPlatformDisambiguator): Configuration = error("stub")

private abstract class KotlinSetupSharedNpmProjectTask {
    abstract val reportFiles: ConfigurableFileCollection
}

private inline fun <reified T : KotlinSetupSharedNpmProjectTask> Project.registerTask(name: String, noinline configure: (T) -> Unit): Unit = error("stub")
