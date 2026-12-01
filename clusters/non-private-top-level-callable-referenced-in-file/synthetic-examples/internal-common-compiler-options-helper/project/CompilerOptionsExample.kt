package example.compileroptions

internal fun ObjectFactory.KotlinJvmCompilerOptionsDefault(project: Project): KotlinJvmCompilerOptions {
    return newInstance<KotlinJvmCompilerOptionsDefault>()
        .configureCommonCompilerOptions(project)
}

internal fun <T : KotlinCommonCompilerOptions> T.configureCommonCompilerOptions(
    project: Project
): T = apply {
    configureLogging(project.logger)
    configureExperimentalTryNext(project.kotlinPropertiesProvider, project.providers)
}

private fun <T : KotlinCommonCompilerOptions> T.configureLogging(logger: Logger): T = apply {
    verbose.convention(logger.isDebugEnabled)
}

private fun <T : KotlinCommonCompilerOptions> T.configureExperimentalTryNext(
    kotlinProperties: PropertiesProvider,
    providerFactory: ProviderFactory
): T = error("Stub")

interface KotlinCommonCompilerToolOptions {
    val verbose: Property<Boolean>
}

interface KotlinCommonCompilerOptions : KotlinCommonCompilerToolOptions
interface KotlinJvmCompilerOptions : KotlinCommonCompilerOptions

abstract class KotlinCommonCompilerToolOptionsDefault @Inject constructor(
    objectFactory: ObjectFactory
) : KotlinCommonCompilerToolOptions

abstract class KotlinCommonCompilerOptionsDefault @Inject constructor(
    objectFactory: ObjectFactory
) : KotlinCommonCompilerToolOptionsDefault(objectFactory), KotlinCommonCompilerOptions

abstract class KotlinJvmCompilerOptionsDefault @Inject constructor(
    objectFactory: ObjectFactory
) : KotlinCommonCompilerOptionsDefault(objectFactory), KotlinJvmCompilerOptions

@Target(AnnotationTarget.CONSTRUCTOR)
annotation class Inject

interface ObjectFactory {
    fun <T : Any> newInstance(type: Class<T>, vararg parameters: Any): T
}

private inline fun <reified T : Any> ObjectFactory.newInstance(): T = newInstance(T::class.java)

interface Project {
    val logger: Logger
    val providers: ProviderFactory
}

interface Logger {
    val isDebugEnabled: Boolean
}

interface Property<T> {
    fun convention(value: T?): Property<T>
}

interface ProviderFactory

class PropertiesProvider private constructor(private val project: Project)

private val Project.kotlinPropertiesProvider: PropertiesProvider
    get() = error("Stub")
