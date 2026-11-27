package org.jetbrains.kotlin.gradle.targets.web.npm

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.BasePlugin
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.targets.js.nodejs.JsPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import org.jetbrains.kotlin.gradle.targets.web.npm.shared.KotlinSetupSharedNpmProjectTask
import org.jetbrains.kotlin.gradle.tasks.registerTask

@ExperimentalKotlinGradlePluginApi
class KotlinSharedNpmProjectPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        check(project.path == Project.PATH_SEPARATOR) {
            "${this::class.simpleName} can only be applied to the root project of a build, but was applied to '${project.path}'."
        }

        // Root may have no other plugin; adds clean for build/<platform>/shared-npm-project.
        project.plugins.apply(BasePlugin::class.java)

        setupSharedNpmProject(project, JsPlatformDisambiguator, rootDirectoryName = JsPlatformDisambiguator.jsPlatform)
        setupSharedNpmProject(project, WasmPlatformDisambiguator, rootDirectoryName = WasmPlatformDisambiguator.platformDisambiguator)
    }
}

private val HasPlatformDisambiguator.setupSharedNpmProjectTaskName: String
    get() = extensionName("setupSharedNpmProject")

internal fun setupSharedNpmProject(project: Project, platform: HasPlatformDisambiguator, rootDirectoryName: String) {
    project.registerTask<KotlinSetupSharedNpmProjectTask>(platform.setupSharedNpmProjectTaskName) { task ->
        task.outputDirectory.convention(project.layout.buildDirectory.dir("$rootDirectoryName/shared-npm-project"))
    }
}
