package org.jetbrains.kotlin.wasm.test.klib

class CustomWasmCompilerSecondStageEnvironmentConfigurator(
    testServices: TestServices,
    wasmTarget: WasmTarget,
) : WasmSecondStageEnvironmentConfigurator(testServices, wasmTarget) {
    override fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {
        super.configureCompilerConfiguration(configuration, module)
        configuration.verifyIr = IrVerificationMode.NONE
        configuration.setupPartialLinkageConfig(PartialLinkageConfig(PartialLinkageLogLevel.DEFAULT))
    }
}

open class WasmSecondStageEnvironmentConfigurator(
    testServices: TestServices,
    wasmTarget: WasmTarget,
) : WasmEnvironmentConfigurator(testServices, wasmTarget) {
    override val compilationStage: CompilationStage
        get() = CompilationStage.SECOND

    override fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {
        super.configureCompilerConfiguration(configuration, module)
        configuration.setupPartialLinkageConfig(PartialLinkageConfig(PartialLinkageLogLevel.ERROR))
    }
}

abstract class WasmEnvironmentConfigurator(
    testServices: TestServices,
    protected val wasmTarget: WasmTarget,
) : EnvironmentConfigurator(testServices), KlibBasedEnvironmentConfigurator {
    override fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {
        configuration.put(WasmConfigurationKeys.WASM_TARGET, wasmTarget)
    }
}

abstract class EnvironmentConfigurator(protected val testServices: TestServices) {
    open val compilationStage: CompilationStage get() = CompilationStage.FIRST
    protected open fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {}
}

interface KlibBasedEnvironmentConfigurator

enum class CompilationStage { FIRST, SECOND }
enum class WasmTarget(val alias: String) { JS("wasm-js"), WASI("wasm-wasi") }
data class TestModule(val name: String)
class TestServices

data class PartialLinkageConfig(val logLevel: PartialLinkageLogLevel) {
    companion object {
        val DEFAULT = PartialLinkageConfig(PartialLinkageLogLevel.DEFAULT)
    }
}

enum class PartialLinkageLogLevel {
    SILENT, INFO, WARNING, ERROR;

    companion object {
        val DEFAULT = SILENT
    }
}

enum class IrVerificationMode { NONE, WARNING, ERROR }

class CompilerConfigurationKey<out T : Any>

class CompilerConfiguration {
    private val values = mutableMapOf<CompilerConfigurationKey<*>, Any>()

    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: CompilerConfigurationKey<T>): T? = values[key] as T?

    fun <T : Any> put(key: CompilerConfigurationKey<T>, value: T) {
        values[key] = value
    }
}

object WasmConfigurationKeys {
    val WASM_TARGET = CompilerConfigurationKey<WasmTarget>()
}

private val VERIFY_IR = CompilerConfigurationKey<IrVerificationMode>()
private val PARTIAL_LINKAGE_CONFIGURATION = CompilerConfigurationKey<PartialLinkageConfig>()

var CompilerConfiguration.verifyIr: IrVerificationMode?
    get() = get(VERIFY_IR)
    set(value) { put(VERIFY_IR, requireNotNull(value)) }

val CompilerConfiguration.partialLinkageConfig: PartialLinkageConfig
    get() = this[PARTIAL_LINKAGE_CONFIGURATION] ?: PartialLinkageConfig.DEFAULT

fun CompilerConfiguration.setupPartialLinkageConfig(config: PartialLinkageConfig) {
    put(PARTIAL_LINKAGE_CONFIGURATION, config)
}
