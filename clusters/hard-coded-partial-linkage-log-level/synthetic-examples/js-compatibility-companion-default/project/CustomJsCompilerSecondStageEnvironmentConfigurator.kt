package org.jetbrains.kotlin.js.test.klib

class CustomJsCompilerSecondStageEnvironmentConfigurator(testServices: TestServices) : JsSecondStageEnvironmentConfigurator(testServices) {
    override fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {
        super.configureCompilerConfiguration(configuration, module)
        configuration.verifyIr = IrVerificationMode.NONE
        configuration.setupPartialLinkageConfig(PartialLinkageConfig(PartialLinkageLogLevel.DEFAULT))
    }
}

open class JsSecondStageEnvironmentConfigurator(testServices: TestServices) : JsEnvironmentConfigurator(testServices) {
    override val compilationStage: CompilationStage
        get() = CompilationStage.SECOND

    override fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {
        if (!module.targetPlatform(testServices).isJs()) return
        super.configureCompilerConfiguration(configuration, module)
        configuration.setupPartialLinkageConfig(PartialLinkageConfig(PartialLinkageLogLevel.ERROR))
    }
}

abstract class JsEnvironmentConfigurator(testServices: TestServices) : EnvironmentConfigurator(testServices) {
    override fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {}
}

abstract class EnvironmentConfigurator(protected val testServices: TestServices) {
    open val compilationStage: CompilationStage get() = CompilationStage.FIRST
    protected open fun configureCompilerConfiguration(configuration: CompilerConfiguration, module: TestModule) {}
}

enum class CompilationStage { FIRST, SECOND }

data class TestModule(val name: String)
class TestServices(val targetPlatformProvider: TargetPlatformProvider)
abstract class TargetPlatformProvider {
    abstract fun getTargetPlatform(module: TestModule): TargetPlatform
}
class TargetPlatform(val targetsJs: Boolean)
fun TestModule.targetPlatform(testServices: TestServices): TargetPlatform = testServices.targetPlatformProvider.getTargetPlatform(this)
fun TargetPlatform.isJs(): Boolean = targetsJs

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
