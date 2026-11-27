package org.jetbrains.kotlin.gradle.targets.web.npm

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.BasePlugin
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

@ExperimentalKotlinGradlePluginApi
class KotlinSharedNpmProjectPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        check(project.path == Project.PATH_SEPARATOR) {
            "${this::class.simpleName} can only be applied to the root project of a build, but was applied to '${project.path}'."
        }

        // `clean` task.
        project.plugins.apply(BasePlugin::class.java)
    }
}
