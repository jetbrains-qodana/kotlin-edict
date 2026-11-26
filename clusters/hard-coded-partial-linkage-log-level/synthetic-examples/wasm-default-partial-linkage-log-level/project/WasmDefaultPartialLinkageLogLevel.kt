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

class TestServices
class TestModule
class WasmTarget

open class WasmSecondStageEnvironmentConfigurator(
    testServices: TestServices,
    wasmTarget: WasmTarget,
) {
    open fun configureCompilerConfiguration(
        configuration: CompilerConfiguration,
        module: TestModule,
    ) {}
}

class CustomWasmCompilerSecondStageEnvironmentConfigurator(
    testServices: TestServices,
    wasmTarget: WasmTarget,
) : WasmSecondStageEnvironmentConfigurator(testServices, wasmTarget) {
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
