package edict.examples.klibvisibility

import java.util.IdentityHashMap
import kotlin.reflect.KProperty

class KotlinLibrary

class IrModuleFragment

interface ModuleVisibilityProvider {
    fun canSeeInternals(thisModule: IrModuleFragment, otherModule: IrModuleFragment): Boolean
}

private class IrAttributeDelegate<Element : Any, Value : Any>(val copyByDefault: Boolean) {
    private val values = IdentityHashMap<Element, Value>()

    operator fun getValue(thisRef: Element, property: KProperty<*>): Value? = values[thisRef]

    operator fun setValue(thisRef: Element, property: KProperty<*>, value: Value?) {
        if (value == null) values.remove(thisRef) else values[thisRef] = value
    }
}

private fun <Element : Any, Value : Any> irAttribute(copyByDefault: Boolean): IrAttributeDelegate<Element, Value> =
    IrAttributeDelegate(copyByDefault)

var IrModuleFragment.kotlinLibrary: KotlinLibrary? by irAttribute(copyByDefault = true)
var IrModuleFragment.moduleVisibilityProvider: ModuleVisibilityProvider? by irAttribute(copyByDefault = true)

class KotlinIrLinker {
    private val klibModules = mutableMapOf<KotlinLibrary, IrModuleFragment>()
    private val nonKlibModules = mutableListOf<IrModuleFragment>()

    fun registerModule(kotlinLibrary: KotlinLibrary?): IrModuleFragment {
        val moduleFragment = IrModuleFragment()
        moduleFragment.kotlinLibrary = kotlinLibrary
        moduleFragment.moduleVisibilityProvider = IrLinkerModuleVisibilityProvider
        if (kotlinLibrary != null) {
            klibModules[kotlinLibrary] = moduleFragment
        } else {
            nonKlibModules += moduleFragment
        }
        return moduleFragment
    }
}

private object IrLinkerModuleVisibilityProvider : ModuleVisibilityProvider {
    override fun canSeeInternals(thisModule: IrModuleFragment, otherModule: IrModuleFragment): Boolean {
        if (otherModule.moduleVisibilityProvider !is IrLinkerModuleVisibilityProvider) return false
        if (thisModule == otherModule) return true

        val fromModuleKlib = thisModule.kotlinLibrary ?: return false
        val toModuleKlib = otherModule.kotlinLibrary
        if (toModuleKlib == null) return false
        return fromModuleKlib == toModuleKlib
    }
}
