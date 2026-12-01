package org.jetbrains.kotlin.ir.util

import kotlin.reflect.KProperty

interface IrElement
abstract class IrElementBase : IrElement
abstract class IrModuleFragment : IrElementBase(), IrElement {
    internal var visibilityProviderAttribute: ModuleVisibilityProvider? = null
}

interface ModuleVisibilityProvider {
    fun canSeeInternals(thisModule: IrModuleFragment, otherModule: IrModuleFragment): Boolean
}

private class ModuleVisibilityAttribute(val copyByDefault: Boolean) {
    operator fun getValue(thisRef: IrModuleFragment, property: KProperty<*>): ModuleVisibilityProvider? =
        thisRef.visibilityProviderAttribute

    operator fun setValue(thisRef: IrModuleFragment, property: KProperty<*>, value: ModuleVisibilityProvider?) {
        thisRef.visibilityProviderAttribute = value
    }
}

private fun irAttribute(copyByDefault: Boolean): ModuleVisibilityAttribute = ModuleVisibilityAttribute(copyByDefault)

var IrModuleFragment.moduleVisibilityProvider: ModuleVisibilityProvider? by irAttribute(copyByDefault = false)

fun IrModuleFragment.canSeeInternalsOf(otherModule: IrModuleFragment): Boolean {
    return otherModule.moduleVisibilityProvider?.canSeeInternals(this, otherModule) == true
}
