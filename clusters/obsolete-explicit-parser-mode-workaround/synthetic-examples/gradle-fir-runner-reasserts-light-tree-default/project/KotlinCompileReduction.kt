import KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext.Companion.create

@CacheableTask
abstract class KotlinCompile @Inject constructor(
    final override val compilerOptions: KotlinJvmCompilerOptions,
    workerExecutor: WorkerExecutor,
    objectFactory: ObjectFactory,
) : AbstractKotlinCompile<K2JVMCompilerArguments>(objectFactory, workerExecutor), KotlinJvmCompileDsl {

    @get:Input
    internal val useFirRunner: Property<Boolean> = objectFactory.propertyWithConvention(false)

    override fun createCompilerArguments(
        context: KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext,
    ): K2JVMCompilerArguments = context.create<K2JVMCompilerArguments> {
        primitive { args ->
            if (useFirRunner.get()) {
                @Suppress("DEPRECATION")
                if (compilerOptions.languageVersion.orElse(KotlinVersion.DEFAULT).get() < KotlinVersion.KOTLIN_2_0) {
                    reportDiagnostic(
                        KotlinToolingDiagnostics.IcFirMisconfigurationLV(path, compilerOptions.languageVersion.get())
                    )
                }

                args.useFirIC = true
                args.useFirLT = true
            }
        }
    }
}

class K2JVMCompilerArguments : CommonCompilerArguments()

abstract class CommonCompilerArguments : CommonToolArguments() {
    var useFirIC: Boolean = false
        set(value) {
            checkFrozen()
            field = value
        }

    @all:Deprecated("The light tree mode is enabled by default, and it will become the only available mode in one of the future releases.")
    @Argument(value = "-Xuse-fir-lt", description = "Compile using the LightTree parser with the frontend IR.", deprecatedVersion = "2.4.20")
    var useFirLT: Boolean = true
        set(value) {
            checkFrozen()
            field = value
        }
}

@Target(AnnotationTarget.PROPERTY)
annotation class Argument(val value: String, val description: String, val deprecatedVersion: String)

abstract class CommonToolArguments : Freezable(), java.io.Serializable

abstract class Freezable {
    private var frozen: Boolean = false

    protected fun checkFrozen() {
        if (frozen) throw IllegalStateException("Instance of ${this::class} is frozen")
    }
}

interface KotlinCompilerArgumentsProducer {
    interface CreateCompilerArgumentsContext {
        fun <T : CommonToolArguments> create(
            type: kotlin.reflect.KClass<T>, action: ContributeCompilerArgumentsContext<T>.() -> Unit,
        ): T

        companion object {
            inline fun <reified T : CommonToolArguments> CreateCompilerArgumentsContext.create(
                noinline action: ContributeCompilerArgumentsContext<T>.() -> Unit,
            ): T = create(T::class, action)
        }
    }

    interface ContributeCompilerArgumentsContext<T : CommonToolArguments> {
        fun primitive(contribution: (args: T) -> Unit)
    }

    fun createCompilerArguments(context: CreateCompilerArgumentsContext): CommonToolArguments
}

internal class CreateCompilerArgumentsContextImpl(private val includePrimitive: Boolean, private val isLenient: Boolean) :
    KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext {
    override fun <T : CommonToolArguments> create(
        type: kotlin.reflect.KClass<T>, action: KotlinCompilerArgumentsProducer.ContributeCompilerArgumentsContext<T>.() -> Unit,
    ): T {
        val constructor = type.java.constructors.firstOrNull { it.parameters.isEmpty() }
            ?: throw IllegalArgumentException("'${type.qualifiedName}' does not have an empty constructor")
        val arguments = type.java.cast(constructor.newInstance())
        val context = object : KotlinCompilerArgumentsProducer.ContributeCompilerArgumentsContext<T> {
            override fun primitive(contribution: (args: T) -> Unit) {
                if (includePrimitive) {
                    try {
                        contribution(arguments)
                    } catch (exception: Throwable) {
                        if (!isLenient) throw exception
                    }
                }
            }
        }
        context.action()
        return arguments
    }
}

abstract class AbstractKotlinCompile<T : CommonCompilerArguments>(objectFactory: ObjectFactory, workerExecutor: WorkerExecutor) :
    KotlinCompilerArgumentsProducer {
    abstract val path: String
    abstract fun reportDiagnostic(diagnostic: ToolingDiagnostic)
}

interface KotlinJvmCompileDsl {
    val compilerOptions: KotlinJvmCompilerOptions
}

interface KotlinJvmCompilerOptions {
    val languageVersion: Property<KotlinVersion>
}

interface Property<T> : Provider<T> {
    fun convention(value: T): Property<T>
}

interface Provider<T> {
    fun get(): T
    fun orElse(value: T): Provider<T>
}

interface ObjectFactory {
    fun <T> property(): Property<T>
}

internal inline fun <reified T> ObjectFactory.propertyWithConvention(conventionValue: T): Property<T> =
    property<T>().convention(conventionValue)

interface WorkerExecutor
annotation class CacheableTask
annotation class Inject
annotation class Input

enum class KotlinVersion {
    @Deprecated("Unsupported", level = DeprecationLevel.ERROR)
    KOTLIN_1_9,
    @Deprecated("Will be removed soon")
    KOTLIN_2_0,
    KOTLIN_2_4;

    companion object {
        val DEFAULT = KOTLIN_2_4
    }
}

class ToolingDiagnostic(val taskPath: String, val languageVersion: KotlinVersion)

object KotlinToolingDiagnostics {
    object IcFirMisconfigurationLV {
        operator fun invoke(taskPath: String, languageVersion: KotlinVersion): ToolingDiagnostic =
            ToolingDiagnostic(taskPath, languageVersion)
    }
}
