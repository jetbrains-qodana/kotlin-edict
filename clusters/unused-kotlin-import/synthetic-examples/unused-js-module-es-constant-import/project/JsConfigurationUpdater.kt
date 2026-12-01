package org.jetbrains.kotlin.cli.pipeline.web.js

import org.jetbrains.kotlin.cli.CliDiagnostics.WEB_ARGUMENT_ERROR
import org.jetbrains.kotlin.cli.common.arguments.K2JSCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.K2JsArgumentConstants.MODULE_ES
import org.jetbrains.kotlin.cli.js.moduleKindMap
import org.jetbrains.kotlin.cli.js.targetVersion
import org.jetbrains.kotlin.cli.pipeline.ArgumentsPipelineArtifact
import org.jetbrains.kotlin.cli.pipeline.ConfigurationUpdater
import org.jetbrains.kotlin.cli.report
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.js.config.*

object JsConfigurationUpdater : ConfigurationUpdater<K2JSCompilerArguments>() {
    override fun fillConfiguration(
        input: ArgumentsPipelineArtifact<K2JSCompilerArguments>,
        configuration: CompilerConfiguration,
    ) {
        if (configuration.wasmCompilation) return

        val arguments = input.arguments
        fillConfiguration(configuration, arguments)
    }

    private fun fillConfiguration(configuration: CompilerConfiguration, arguments: K2JSCompilerArguments) {
        val targetVersion = initializeAndCheckTargetVersion(arguments, configuration)
        val isES2015PlusTarget = targetVersion != null && targetVersion >= EcmaVersion.es2015

        configuration.moduleKind = configuration.moduleKind
            ?: moduleKindMap[arguments.moduleKind]
            ?: ModuleKind.ES.takeIf { isES2015PlusTarget }
            ?: ModuleKind.UMD
    }

    private fun initializeAndCheckTargetVersion(
        arguments: K2JSCompilerArguments,
        configuration: CompilerConfiguration,
    ): EcmaVersion? {
        val targetVersion = arguments.targetVersion
        if (targetVersion == null) {
            configuration.report(WEB_ARGUMENT_ERROR, "Unsupported ECMA version: ${arguments.target}")
        }
        return targetVersion
    }
}
