package org.jetbrains.kotlin.backend.konan.lower

import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrSpreadElement
import org.jetbrains.kotlin.ir.expressions.IrVarargElement
import org.jetbrains.kotlin.ir.util.hasShape
import org.jetbrains.kotlin.ir.util.isStatic
import org.jetbrains.kotlin.ir.util.isVararg
import org.jetbrains.kotlin.util.OperatorNameConventions

private fun checkCanUnwrapVariadicArguments(elements: List<IrVarargElement>, irBuiltIns: IrBuiltIns) {
    for (element in elements) when (element) {
        is IrSpreadElement -> {
            val expression = element.expression
            if (expression is IrCall && expression.isReferenceArrayFactory(irBuiltIns)) continue
            error("C variadic spread requires an array factory")
        }
        else -> Unit
    }
}

private fun IrCall.isReferenceArrayFactory(irBuiltIns: IrBuiltIns): Boolean {
    if (symbol == irBuiltIns.arrayOf) return true
    return symbol.owner.name == OperatorNameConventions.OF && symbol.owner.parent == irBuiltIns.arrayClass.owner &&
            symbol.owner.isStatic && symbol.owner.hasShape(regularParameters = 1) && symbol.owner.parameters[0].isVararg
}
