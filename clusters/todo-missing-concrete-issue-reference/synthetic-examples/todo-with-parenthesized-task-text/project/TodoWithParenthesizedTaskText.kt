internal object WebCommonSerializationPipelinePhase {
    fun executePhase(input: WebFir2IrPipelineArtifact): WebFir2IrPipelineArtifact {
        serializeCommonMetadataIfNeeded(input)
        return input
    }

    // TODO (unify with JVM)
    private fun serializeCommonMetadataIfNeeded(input: WebFir2IrPipelineArtifact) {
        val configuration = input.configuration
        if (!configuration.jsIncrementalCompilationEnabled) return
    }
}

internal class WebFir2IrPipelineArtifact(val configuration: Configuration)
internal class Configuration(val jsIncrementalCompilationEnabled: Boolean)
