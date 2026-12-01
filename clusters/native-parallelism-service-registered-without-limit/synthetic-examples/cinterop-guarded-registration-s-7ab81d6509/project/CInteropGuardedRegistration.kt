package edict.examples.cinteropguarded

import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.provider.Provider
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.TaskCollection

internal val KotlinNativeToolParallelismLimitSetupAction = KotlinProjectSetupAction {
    limitParallelismOf<CInteropCommonizerTask>(kotlinPropertiesProvider.nativeCommonizeCInteropMaxWorkers)
}

private inline fun <reified T : Task> Project.limitParallelismOf(maxParallelUsages: Int?) {
    if (maxParallelUsages == null) return
    val limitService = registerKotlinNativeParallelismLimitService(T::class.java, maxParallelUsages)
    tasks.withType<T>().configureEach { it.usesService(limitService) }
}

internal fun Project.registerKotlinNativeParallelismLimitService(
    taskType: Class<out Task>,
    maxParallelUsages: Int,
): Provider<out BuildService<*>> =
    gradle.sharedServices.registerIfAbsent(
        parallelismLimitServiceName(taskType),
        KotlinNativeToolParallelismLimitService::class.java
    ) { spec ->
        spec.maxParallelUsages.set(maxParallelUsages)
    }

internal fun parallelismLimitServiceName(taskType: Class<out Task>): String =
    "$PARALLELISM_LIMIT_SERVICE_NAME${taskType.simpleName}"

private const val PARALLELISM_LIMIT_SERVICE_NAME = "KotlinNativeToolParallelismLimitService"
private abstract class KotlinNativeToolParallelismLimitService : BuildService<BuildServiceParameters.None>

internal fun interface KotlinProjectSetupAction {
    fun Project.invoke()
}

@CacheableTask
internal abstract class CInteropCommonizerTask : DefaultTask()

private inline fun <reified S : Task> TaskCollection<in S>.withType(): TaskCollection<S> = withType(S::class.java)

private val Project.kotlinPropertiesProvider: PropertiesProvider
    get() = PropertiesProvider(this)

private class PropertiesProvider(private val project: Project) {
    val nativeCommonizeCInteropMaxWorkers: Int?
        get() = property(KOTLIN_NATIVE_COMMONIZE_CINTEROP_MAX_WORKERS).orNull?.toIntOrNull()

    private fun property(propertyName: String): Provider<String> = project.providers.provider {
        val extra = project.extensions.extraProperties
        (if (extra.has(propertyName)) extra.get(propertyName)?.toString() else null)
            ?: project.providers.gradleProperty(propertyName).orNull
            ?: localProperties.getProperty(propertyName)
    }

    private val localProperties: Properties by lazy {
        Properties().apply {
            val propertiesFile = project.rootProject.file("local.properties")
            if (propertiesFile.isFile) propertiesFile.inputStream().use { load(it) }
        }
    }
}

private const val KOTLIN_NATIVE_COMMONIZE_CINTEROP_MAX_WORKERS = "kotlin.native.commonizeCInteropMaxWorkers"
