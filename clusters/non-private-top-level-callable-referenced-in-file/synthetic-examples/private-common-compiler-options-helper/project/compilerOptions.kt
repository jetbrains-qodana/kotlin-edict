package org.jetbrains.kotlin.gradle.utils

import org.gradle.api.Project
import org.gradle.api.logging.Logger
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ProviderFactory
import org.jetbrains.kotlin.gradle.dsl.KotlinCommonCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptionsDefault
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.plugin.PropertiesProvider
import org.jetbrains.kotlin.gradle.plugin.PropertiesProvider.Companion.kotlinPropertiesProvider

internal fun ObjectFactory.KotlinJvmCompilerOptionsDefault(project: Project): KotlinJvmCompilerOptions {
    return newInstance<KotlinJvmCompilerOptionsDefault>()
        .configureCommonCompilerOptions(project)
}

private fun <T : KotlinCommonCompilerOptions> T.configureCommonCompilerOptions(project: Project): T = apply {
    configureLogging(project.logger)
    configureExperimentalTryNext(project.kotlinPropertiesProvider, project.providers)
}

private fun <T : KotlinCommonCompilerOptions> T.configureLogging(logger: Logger): T = apply {
    verbose.convention(logger.isDebugEnabled)
}

private fun <T : KotlinCommonCompilerOptions> T.configureExperimentalTryNext(
    kotlinProperties: PropertiesProvider,
    providerFactory: ProviderFactory
): T = apply {
    languageVersion.convention(
        kotlinProperties.kotlinExperimentalTryNext.mapOrNull(providerFactory) { enabled ->
            @Suppress("TYPE_MISMATCH")
            if (enabled) KotlinVersion.nextKotlinLanguageVersion else null
        }
    )
}

internal val KotlinVersion.Companion.nextKotlinLanguageVersion get() = KotlinVersion.values().first { it > KotlinVersion.DEFAULT }
