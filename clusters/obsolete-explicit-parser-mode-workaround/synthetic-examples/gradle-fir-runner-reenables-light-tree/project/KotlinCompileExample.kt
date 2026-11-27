package edict.examples

import edict.examples.KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext.Companion.create
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import javax.inject.Inject
import kotlin.reflect.KClass

@CacheableTask
abstract class KotlinCompile @Inject constructor(
    objectFactory: ObjectFactory,
) : AbstractKotlinCompile<K2JVMCompilerArguments>() {
    @get:Input
    internal val useFirRunner: Property<Boolean> = objectFactory.propertyWithConvention(false)

    override fun createCompilerArguments(
        context: KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext,
    ): K2JVMCompilerArguments = context.create<K2JVMCompilerArguments> {
        primitive { args ->
            if (useFirRunner.get()) {
                args.useFirIC = true
                args.useFirLT = true
            }
        }
    }
}

private inline fun <reified T : Any> ObjectFactory.propertyWithConvention(conventionValue: T): Property<T> =
    property(T::class.java).convention(conventionValue)

abstract class AbstractKotlinCompile<T : CommonCompilerArguments> : KotlinCompilerArgumentsProducer {
    abstract override fun createCompilerArguments(context: KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext): T
}

interface KotlinCompilerArgumentsProducer {
    fun createCompilerArguments(context: CreateCompilerArgumentsContext = CreateCompilerArgumentsContext.default): CommonToolArguments

    interface CreateCompilerArgumentsContext {
        fun <T : CommonToolArguments> create(type: KClass<T>, action: ContributeCompilerArgumentsContext<T>.() -> Unit): T

        companion object {
            val default: CreateCompilerArgumentsContext = CreateCompilerArgumentsContextImpl()

            inline fun <reified T : CommonToolArguments> CreateCompilerArgumentsContext.create(
                noinline action: ContributeCompilerArgumentsContext<T>.() -> Unit,
            ): T = create(T::class, action)
        }
    }

    interface ContributeCompilerArgumentsContext<T : CommonToolArguments> {
        fun primitive(contribution: (args: T) -> Unit)
    }
}

private class CreateCompilerArgumentsContextImpl : KotlinCompilerArgumentsProducer.CreateCompilerArgumentsContext {
    override fun <T : CommonToolArguments> create(
        type: KClass<T>,
        action: KotlinCompilerArgumentsProducer.ContributeCompilerArgumentsContext<T>.() -> Unit,
    ): T {
        val arguments = type.java.getConstructor().newInstance()
        val context = object : KotlinCompilerArgumentsProducer.ContributeCompilerArgumentsContext<T> {
            override fun primitive(contribution: (args: T) -> Unit) = contribution(arguments)
        }
        context.action()
        return arguments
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
    var useFirLT: Boolean = true
        set(value) {
            checkFrozen()
            field = value
        }
}

abstract class CommonToolArguments : Freezable(), java.io.Serializable

abstract class Freezable {
    private var frozen: Boolean = false

    protected fun checkFrozen() {
        check(!frozen)
    }
}
