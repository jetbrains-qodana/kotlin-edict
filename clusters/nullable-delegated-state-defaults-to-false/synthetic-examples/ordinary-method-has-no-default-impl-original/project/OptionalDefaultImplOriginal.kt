package edict.examples.defaultimpl

import java.util.IdentityHashMap
import kotlin.reflect.KProperty

open class IrFunction(val returnTypeIsPrimitive: Boolean)

class IrSimpleFunction(
    returnTypeIsPrimitive: Boolean,
    val overridden: List<IrFunction> = emptyList(),
) : IrFunction(returnTypeIsPrimitive)

private class IrAttributeDelegate<Element : Any, Value : Any>(val copyByDefault: Boolean) {
    private val values = IdentityHashMap<Element, Value>()

    operator fun getValue(thisRef: Element, property: KProperty<*>): Value? = values[thisRef]

    operator fun setValue(thisRef: Element, property: KProperty<*>, value: Value?) {
        if (value == null) values.remove(thisRef) else values[thisRef] = value
    }
}

private fun <Element : Any, Value : Any> irAttribute(copyByDefault: Boolean): IrAttributeDelegate<Element, Value> =
    IrAttributeDelegate(copyByDefault)

var IrSimpleFunction.originalFunctionForDefaultImpl: IrSimpleFunction? by irAttribute(copyByDefault = false)

fun generateDefaultImpl(interfaceFun: IrSimpleFunction): IrSimpleFunction =
    IrSimpleFunction(interfaceFun.returnTypeIsPrimitive).also {
        it.originalFunctionForDefaultImpl = interfaceFun
    }

class MethodSignatureMapper {
    fun forceBoxedReturnType(function: IrFunction): Boolean =
        forceBoxedReturnTypeOnOverride(function) || forceBoxedReturnTypeOnDefaultImplFun(function)

    private fun forceBoxedReturnTypeOnOverride(function: IrFunction): Boolean =
        function is IrSimpleFunction &&
                function.returnTypeIsPrimitive &&
                function.overridden.any { !it.returnTypeIsPrimitive }

    private fun forceBoxedReturnTypeOnDefaultImplFun(function: IrFunction): Boolean {
        if (function !is IrSimpleFunction) return false
        val originalFun = function.originalFunctionForDefaultImpl ?: return false
        return forceBoxedReturnTypeOnOverride(originalFun)
    }
}
