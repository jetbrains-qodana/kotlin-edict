package edict.examples.inlinepropertylimit

import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.provider.Provider
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

internal fun configureNativeTask(task: Task, project: Project) {
    task.usesService(
        project.registerKotlinNativeParallelismLimitService(
            name = "nativeCompile",
            maxParallelUsagesCalculatorStrategy = {
                project.providers.gradleProperty("kotlin.native.compileMaxWorkers").orNull?.toIntOrNull()
            },
        ),
    )
}

private fun Project.registerKotlinNativeParallelismLimitService(
    name: String,
    maxParallelUsagesCalculatorStrategy: MaxParallelUsagesCalculatorStrategy,
    vararg maxParallelUsagesCalculatorFallbackStrategies: MaxParallelUsagesCalculatorStrategy,
): Provider<out BuildService<*>> =
    gradle.sharedServices.registerIfAbsent(name, KotlinNativeToolParallelismLimitService::class.java) { spec ->
        val limit = maxParallelUsagesCalculatorStrategy.calculateMaxParallelUsages()
            ?: maxParallelUsagesCalculatorFallbackStrategies.firstNotNullOfOrNull { it.calculateMaxParallelUsages() }
        if (limit != null) spec.maxParallelUsages.set(limit)
    }

private fun interface MaxParallelUsagesCalculatorStrategy {
    fun calculateMaxParallelUsages(): Int?
}

private abstract class KotlinNativeToolParallelismLimitService : BuildService<BuildServiceParameters.None>
