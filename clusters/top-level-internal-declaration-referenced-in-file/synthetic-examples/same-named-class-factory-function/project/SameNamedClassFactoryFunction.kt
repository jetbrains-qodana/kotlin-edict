package sample

class ObjectFactory {
    inline fun <reified T> newInstance(): T = error("stub")
}

internal abstract class AbiFiltersSpecImpl

/** Creates an instance of [AbiFiltersSpecImpl]. */
internal fun ObjectFactory.AbiFiltersSpecImpl(): AbiFiltersSpecImpl =
    newInstance<AbiFiltersSpecImpl>()
