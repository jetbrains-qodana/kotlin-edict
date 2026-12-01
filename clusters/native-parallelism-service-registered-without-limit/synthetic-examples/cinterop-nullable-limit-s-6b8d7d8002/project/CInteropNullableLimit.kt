package edict.examples.cinteropunlimited

import java.util.Properties
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.OutputDirectory
import org.gradle.work.DisableCachingByDefault

@CacheableTask
internal abstract class CInteropCommonizerTask
@Inject constructor(
    private val objectFactory: ObjectFactory,
    providerFactory: ProviderFactory,
) : AbstractCInteropCommonizerTask() {
    init {
        usesService(
            project.registerKotlinNativeParallelismLimitService(
                name = "CInteropCommonizerTask",
                maxParallelUsages = project.kotlinPropertiesProvider.nativeCommonizeCInteropMaxWorkers,
            )
        )
    }
}

@DisableCachingByDefault(because = "Abstract super-class, not to be instantiated directly")
internal abstract class AbstractCInteropCommonizerTask : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty
}

internal fun Project.registerKotlinNativeParallelismLimitService(
    name: String,
    maxParallelUsages: Int?,
): Provider<out BuildService<*>> =
    gradle.sharedServices.registerIfAbsent(
        "$PARALLELISM_LIMIT_SERVICE_NAME$name",
        KotlinNativeToolParallelismLimitService::class.java
    ) { spec ->
        if (maxParallelUsages != null) {
            spec.maxParallelUsages.set(maxParallelUsages)
        }
    }

private const val PARALLELISM_LIMIT_SERVICE_NAME = "KotlinNativeToolParallelismLimitService"
private abstract class KotlinNativeToolParallelismLimitService : BuildService<BuildServiceParameters.None>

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
