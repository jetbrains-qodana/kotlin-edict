package edict.examples.visibilitypredicate

import kotlin.reflect.KProperty

private class Attribute<Value : Any> {
    private var value: Value? = null

    operator fun getValue(owner: Any?, property: KProperty<*>): Value? = value

    operator fun setValue(owner: Any?, property: KProperty<*>, newValue: Value?) {
        value = newValue
    }
}

private class Module {
    var visibilityProvider: VisibilityProvider? by Attribute<VisibilityProvider>()
        private set

    fun initialize(provider: VisibilityProvider) {
        visibilityProvider = provider
    }
}

private interface VisibilityProvider {
    fun canSeeInternals(target: Module): Boolean
}

private fun allCanSeeInternals(modules: List<Module>, target: Module): Boolean =
    modules.all { module ->
        val provider = module.visibilityProvider ?: return@all false
        provider.canSeeInternals(target)
    }
