package edict.examples.nativecompile

import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Internal
import org.gradle.work.DisableCachingByDefault

@Suppress("DEPRECATION_ERROR")
@CacheableTask
abstract class KotlinNativeCompile
@Inject
internal constructor(
    @get:Internal
    @Transient
    final override val compilation: KotlinCompilationInfo,
    override val compilerOptions: KotlinNativeCompilerOptions,
    private val objectFactory: ObjectFactory,
    providerFactory: ProviderFactory,
) : AbstractKotlinNativeCompile<KotlinCommonOptions, K2NativeCompilerArguments>(objectFactory, providerFactory), KotlinNativeCompileTask {
    init {
        usesService(
            project.registerKotlinNativeParallelismLimitService(
                name = "KotlinNativeCompile",
                maxParallelUsagesFromGradleProperty(project.providers, KOTLIN_NATIVE_COMPILE_MAX_WORKERS),
            )
        )
    }
}

@Suppress("DEPRECATION_ERROR")
@DisableCachingByDefault(because = "Abstract super-class, not to be instantiated directly")
abstract class AbstractKotlinNativeCompile<T : KotlinCommonToolOptions, M : CommonToolArguments>
@Inject constructor(
    private val objectFactory: ObjectFactory,
    private val providerFactory: ProviderFactory,
) : AbstractKotlinCompileTool<M>(objectFactory) {
    @get:Internal
    internal abstract val compilation: KotlinCompilationInfo
}

abstract class AbstractKotlinCompileTool<M : CommonToolArguments>(objectFactory: ObjectFactory) : DefaultTask()
interface KotlinNativeCompileTask {
    val compilerOptions: KotlinNativeCompilerOptions
}
interface KotlinNativeCompilerOptions
interface KotlinCommonToolOptions
interface KotlinCommonOptions : KotlinCommonToolOptions
abstract class CommonToolArguments
class K2NativeCompilerArguments : CommonToolArguments()
class KotlinCompilationInfo

private val KOTLIN_NATIVE_COMPILE_MAX_WORKERS = "kotlin.native.compileMaxWorkers"
private const val PARALLELISM_LIMIT_SERVICE_NAME = "KotlinNativeToolParallelismLimitService"
private abstract class KotlinNativeToolParallelismLimitService : BuildService<BuildServiceParameters.None>

internal fun Project.registerKotlinNativeParallelismLimitService(
    name: String,
    maxParallelUsages: Int,
): Provider<out BuildService<*>> =
    registerKotlinNativeParallelismLimitService(name, maxParallelUsagesCalculatorStrategy = { maxParallelUsages })

internal fun Project.registerKotlinNativeParallelismLimitService(
    name: String,
    maxParallelUsagesCalculatorStrategy: MaxParallelUsagesCalculatorStrategy,
    vararg maxParallelUsagesCalculatorFallbackStrategies: MaxParallelUsagesCalculatorStrategy,
): Provider<out BuildService<*>> =
    gradle.sharedServices.registerIfAbsent(
        "$PARALLELISM_LIMIT_SERVICE_NAME$name",
        KotlinNativeToolParallelismLimitService::class.java
    ) { spec ->
        val maxParallelUsages = maxParallelUsagesCalculatorStrategy.calculateMaxParallelUsages()
            ?: maxParallelUsagesCalculatorFallbackStrategies.firstNotNullOfOrNull { it.calculateMaxParallelUsages() }
        if (maxParallelUsages != null) {
            spec.maxParallelUsages.set(maxParallelUsages)
        }
    }

internal fun interface MaxParallelUsagesCalculatorStrategy {
    fun calculateMaxParallelUsages(): Int?
}

internal fun maxParallelUsagesFromGradleProperty(
    providers: ProviderFactory,
    propertyName: String,
): MaxParallelUsagesCalculatorStrategy =
    MaxParallelUsagesCalculatorStrategy {
        providers.gradleProperty(propertyName).orNull?.toIntOrNull()
    }
