package org.jetbrains.kotlin.cli.jvm.compiler.examples

@OptIn(K1Deprecation::class, CoreEnvironmentDeprecation::class)
class KotlinCoreEnvironment private constructor(
    private val rootsIndex: JvmDependenciesDynamicCompoundIndex,
    val configuration: CompilerConfiguration,
) {
    init {
        val releaseTarget = configuration.get(JVMConfigurationKeys.JDK_RELEASE)
        val perfManager = configuration.perfManager
        val fileFinderFactory = CliVirtualFileFinderFactory(rootsIndex, enableSearchInCtSym = releaseTarget != null, perfManager)
    }
}

class CliVirtualFileFinderFactory(
    val index: JvmDependenciesIndex,
    val enableSearchInCtSym: Boolean,
    private val perfManager: PerformanceManager?,
) : VirtualFileFinderFactory

interface VirtualFileFinderFactory
interface JvmDependenciesIndex
class JvmDependenciesDynamicCompoundIndex(private val shouldOnlyFindFirstClass: Boolean) : JvmDependenciesIndex
abstract class PerformanceManager

class CompilerConfiguration(private val values: Map<CompilerConfigurationKey<*>, Any>) {
    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: CompilerConfigurationKey<T>): T? = values[key] as T?
}

class CompilerConfigurationKey<out T : Any>

object JVMConfigurationKeys {
    @JvmField
    val JDK_RELEASE = CompilerConfigurationKey<Int>()
}

private object CommonConfigurationKeys {
    val PERF_MANAGER = CompilerConfigurationKey<PerformanceManager>()
}

val CompilerConfiguration.perfManager: PerformanceManager?
    get() = get(CommonConfigurationKeys.PERF_MANAGER)

@RequiresOptIn
annotation class K1Deprecation

@RequiresOptIn
annotation class CoreEnvironmentDeprecation
