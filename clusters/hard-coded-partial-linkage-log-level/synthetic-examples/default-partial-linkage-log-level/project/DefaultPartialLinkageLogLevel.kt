enum class PartialLinkageLogLevel {
    DEFAULT,
    SILENT,
}

data class PartialLinkageConfig(val logLevel: PartialLinkageLogLevel)

class CompilerConfiguration {
    var partialLinkageConfig: PartialLinkageConfig? = null
}

fun CompilerConfiguration.setupPartialLinkageConfig(config: PartialLinkageConfig) {
    partialLinkageConfig = config
}

class TestModule

open class JsSecondStageEnvironmentConfigurator {
    open fun configureCompilerConfiguration(
        configuration: CompilerConfiguration,
        module: TestModule,
    ) {}
}

class CustomJsCompilerSecondStageEnvironmentConfigurator : JsSecondStageEnvironmentConfigurator() {
    override fun configureCompilerConfiguration(
        configuration: CompilerConfiguration,
        module: TestModule,
    ) {
        super.configureCompilerConfiguration(configuration, module)
        configuration.setupPartialLinkageConfig(
            PartialLinkageConfig(PartialLinkageLogLevel.DEFAULT)
        )
    }
}
