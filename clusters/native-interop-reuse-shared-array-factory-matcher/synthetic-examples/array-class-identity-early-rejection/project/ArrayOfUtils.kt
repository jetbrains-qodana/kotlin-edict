package org.jetbrains.kotlin.backend.common.ir

import org.jetbrains.kotlin.builtins.StandardNames
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrPackageFragment
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.util.getPackageFragment
import org.jetbrains.kotlin.ir.util.hasShape
import org.jetbrains.kotlin.ir.util.isStatic
import org.jetbrains.kotlin.ir.util.isVararg
import org.jetbrains.kotlin.ir.util.packageFqName
import org.jetbrains.kotlin.util.OperatorNameConventions

private val arrayFactories = setOf("arrayOf", "intArrayOf")
private val arrayClasses = setOf("Array", "IntArray")

fun IrFunction.isArrayOfOrArrayDotOf(): Boolean = isArrayOf() || isArrayDotOf()

private fun IrFunction.hasSingleVarargParameter(): Boolean =
    hasShape(regularParameters = 1) && parameters[0].isVararg

fun IrFunction.isArrayDotOf(arrayClass: IrClassSymbol): Boolean {
    if (parent != arrayClass.owner) return false
    return name == OperatorNameConventions.OF && isStatic && hasSingleVarargParameter()
}

private fun IrFunction.isArrayOf(): Boolean {
    val packageFragment = when (val directParent = parent) {
        is IrClass -> directParent.getPackageFragment()
        is IrPackageFragment -> directParent
        else -> return false
    }
    return packageFragment.packageFqName == StandardNames.BUILT_INS_PACKAGE_FQ_NAME &&
            name.asString() in arrayFactories && hasSingleVarargParameter()
}

private fun IrFunction.isArrayDotOf(): Boolean {
    val klass = parent as? IrClass ?: return false
    return name == OperatorNameConventions.OF && klass.packageFqName == StandardNames.BUILT_INS_PACKAGE_FQ_NAME &&
            klass.name.asString() in arrayClasses && hasSingleVarargParameter()
}
