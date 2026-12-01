package org.jetbrains.kotlin.internal.compilerRunner.native

import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.FileCollection
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.process.ExecOperations
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import org.gradle.workers.WorkQueue
import org.gradle.workers.WorkerExecutor
import javax.inject.Inject

internal abstract class KotlinNativeToolRunner @Inject constructor(
    private val metricsReporterProvider: Provider<BuildMetricsReporter<BuildTimeMetric, BuildPerformanceMetric>>,
    private val classLoadersCachingBuildServiceProvider: Provider<ClassLoadersCachingBuildService>,
    private val toolSpec: ToolSpec,
    private val fusMetricsConsumer: Provider<out BuildFusService<out BuildFusService.Parameters>>,
    private val execOperations: ExecOperations,
    private val workerExecutor: WorkerExecutor,
) {
    /**
     * Flat, worker-safe representation of a single [runTool] invocation: the [ToolSpec]/[ToolArguments] that
     * belong to a [KotlinNativeToolRunner], plus the build services it needs, captured as plain values and
     * build-service references so Gradle can isolate (deep-copy) them when submitting [KotlinNativeToolWorkAction].
     */
    internal interface KotlinNativeToolWorkParameters : WorkParameters {
        val classLoadersCachingService: Property<ClassLoadersCachingBuildService>
        val fusService: Property<BuildFusService<out BuildFusService.Parameters>?>
        val displayName: Property<String>
        val optionalToolName: Property<String>
        val mainClass: Property<String>
        val daemonEntryPoint: Property<String>
        val classpath: ConfigurableFileCollection
        val jvmArgs: ListProperty<String>
        val shouldPassArgumentsViaArgFile: Property<Boolean>
        val collectNativeCompilerMetrics: Property<Boolean>
        val systemProperties: MapProperty<String, String>
        val environment: MapProperty<String, String>
        val environmentBlacklist: SetProperty<String>
        val shouldRunInProcessMode: Property<Boolean>
        val compilerArgumentsLogLevel: Property<KotlinCompilerArgumentsLogLevel>
        val arguments: ListProperty<String>
        val taskPath: Property<String>
    }

    fun runTool(args: ToolArguments): Unit = TODO()

    fun runToolWithWorkers(args: ToolArguments, taskPath: String? = null): WorkQueue =
        workerExecutor.noIsolation().apply {
            submit(KotlinNativeToolWorkAction::class.java) { it.from(this@KotlinNativeToolRunner, args, taskPath) }
        }

    private fun KotlinNativeToolWorkParameters.from(
        runner: KotlinNativeToolRunner,
        args: ToolArguments,
        taskPath: String?,
    ) {
        classLoadersCachingService.set(runner.classLoadersCachingBuildServiceProvider)
        fusService.set(runner.fusMetricsConsumer)

        val toolSpec = runner.toolSpec
        displayName.set(toolSpec.displayName)
        optionalToolName.set(toolSpec.optionalToolName)
        mainClass.set(toolSpec.mainClass)
        daemonEntryPoint.set(toolSpec.daemonEntryPoint)
        classpath.from(toolSpec.classpath)
        jvmArgs.set(toolSpec.jvmArgs)
        shouldPassArgumentsViaArgFile.set(toolSpec.shouldPassArgumentsViaArgFile)
        collectNativeCompilerMetrics.set(toolSpec.collectNativeCompilerMetrics)
        systemProperties.set(toolSpec.systemProperties)
        environment.set(toolSpec.environment)
        environmentBlacklist.set(toolSpec.environmentBlacklist)
        shouldRunInProcessMode.set(args.shouldRunInProcessMode)
        compilerArgumentsLogLevel.set(args.compilerArgumentsLogLevel)
        arguments.set(args.arguments)
        this.taskPath.set(taskPath)
    }

    class ToolSpec(
        val displayName: Provider<String>,
        val optionalToolName: Provider<String>,
        val mainClass: Provider<String>,
        val daemonEntryPoint: Provider<String>,
        val classpath: FileCollection,
        val jvmArgs: ListProperty<String>,
        val shouldPassArgumentsViaArgFile: Provider<Boolean>,
        val collectNativeCompilerMetrics: Provider<Boolean>,
        val systemProperties: Map<String, String> = emptyMap(),
        val environment: Map<String, String> = emptyMap(),
        val environmentBlacklist: Set<String> = emptySet(),
    )

    data class ToolArguments(
        val shouldRunInProcessMode: Boolean,
        val compilerArgumentsLogLevel: KotlinCompilerArgumentsLogLevel,
        val arguments: List<String>,
    )

    internal abstract class KotlinNativeToolWorkAction @Inject constructor(
        private val objectFactory: ObjectFactory,
    ) : WorkAction<KotlinNativeToolWorkParameters> {
        override fun execute(): Unit = TODO()
    }
}

internal abstract class ClassLoadersCachingBuildService : BuildService<ClassLoadersCachingBuildService.Parameters> {
    internal interface Parameters : BuildServiceParameters {
        val classLoaderCacheTimeoutInSeconds: Property<Long>
    }
}

abstract class BuildFusService<T : BuildFusService.Parameters> :
    BuildService<T>, AutoCloseable, org.gradle.tooling.events.OperationCompletionListener {
    interface Parameters : BuildServiceParameters
}

internal enum class KotlinCompilerArgumentsLogLevel(val value: String) {
    ERROR("error"), WARNING("warning"), INFO("info"), DEBUG("debug")
}

interface BuildMetricsReporter<in B : BuildTimeMetric, P : BuildPerformanceMetric>
interface BuildTimeMetric
interface BuildPerformanceMetric
