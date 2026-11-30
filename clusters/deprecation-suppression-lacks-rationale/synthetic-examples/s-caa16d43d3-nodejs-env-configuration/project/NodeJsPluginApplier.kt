package org.jetbrains.kotlin.gradle.targets.web.nodejs

import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.jetbrains.kotlin.gradle.logging.kotlinInfo
import org.jetbrains.kotlin.gradle.targets.js.AbstractEnv
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnv
import org.jetbrains.kotlin.gradle.targets.web.HasPlatformDisambiguator
import kotlin.reflect.KClass

internal class NodeJsPluginApplier(
    private val platformDisambiguate: HasPlatformDisambiguator,
    private val nodeJsEnvSpecKlass: KClass<out BaseNodeJsEnvSpec>,
    private val nodeJsEnvSpecName: String,
    private val nodeJsRootApply: (project: Project) -> BaseNodeJsRootExtension,
) {
    fun apply(project: Project) {
        project.createNodeJsEnvSpec(nodeJsEnvSpecKlass, nodeJsEnvSpecName)
    }

    @Suppress("DEPRECATION_ERROR")
    private fun Project.createNodeJsEnvSpec(
        nodeJsEnvSpecKlass: KClass<out BaseNodeJsEnvSpec>,
        nodeJsEnvSpecName: String,
    ): BaseNodeJsEnvSpec {
        val extensions = extensions
        val objects = objects

        return extensions.create(
            nodeJsEnvSpecName,
            nodeJsEnvSpecKlass.java,
        ).apply {
            installationDirectory.convention(
                objects.directoryProperty().fileValue(
                    gradle.gradleUserHomeDir.also {
                        logger.kotlinInfo("Storing cached files in $it")
                    }
                )
            )
            download.convention(true)
            // set instead of convention because it is possible to have null value https://github.com/gradle/gradle/issues/14768
            downloadBaseUrl.set("https://nodejs.org/dist")
            allowInsecureProtocol.convention(false)
            version.convention("24.16.0")
            command.convention("node")

            addPlatform(this@createNodeJsEnvSpec, this)
        }
    }

    private fun addPlatform(project: Project, extension: BaseNodeJsEnvSpec) = Unit
}

abstract class BaseNodeJsEnvSpec : EnvSpec<NodeJsEnv>()

abstract class EnvSpec<T : AbstractEnv> {
    abstract val download: Property<Boolean>
    abstract val downloadBaseUrl: Property<String>
    abstract val allowInsecureProtocol: Property<Boolean>
    abstract val installationDirectory: DirectoryProperty
    abstract val version: Property<String>
    abstract val command: Property<String>
}
