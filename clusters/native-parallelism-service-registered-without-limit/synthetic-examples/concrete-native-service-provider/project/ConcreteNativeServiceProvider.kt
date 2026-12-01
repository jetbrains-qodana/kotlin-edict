package edict.examples.concretenativeservice

import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

internal fun configureNativeTask(task: Task, project: Project, maxWorkers: Int?) {
    task.usesService(
        project.registerKotlinNativeParallelismLimitService("nativeCompile", maxParallelUsages = maxWorkers),
    )
}

private fun Project.registerKotlinNativeParallelismLimitService(name: String, maxParallelUsages: Int?) =
    gradle.sharedServices.registerIfAbsent(name, KotlinNativeToolParallelismLimitService::class.java) { spec ->
        if (maxParallelUsages != null) spec.maxParallelUsages.set(maxParallelUsages)
    }

private abstract class KotlinNativeToolParallelismLimitService : BuildService<BuildServiceParameters.None>
