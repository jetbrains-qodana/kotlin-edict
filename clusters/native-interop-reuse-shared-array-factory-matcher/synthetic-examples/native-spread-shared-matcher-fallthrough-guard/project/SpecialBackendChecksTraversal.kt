package org.jetbrains.kotlin.backend.konan.lower

import org.jetbrains.kotlin.backend.common.ir.isArrayOfOrArrayDotOf
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrSpreadElement
import org.jetbrains.kotlin.ir.expressions.IrVarargElement
import org.jetbrains.kotlin.ir.util.hasShape
import org.jetbrains.kotlin.ir.util.isStatic
import org.jetbrains.kotlin.ir.util.isVararg
import org.jetbrains.kotlin.util.OperatorNameConventions

private enum class SpreadKind { REFERENCE_ARRAY, PRIMITIVE_ARRAY, OTHER }

private fun classifySpread(element: IrVarargElement, irBuiltIns: IrBuiltIns): SpreadKind {
    when (element) {
        is IrSpreadElement -> {
            val expression = element.expression
            if (expression is IrCall && expression.isReferenceArrayFactory(irBuiltIns)) return SpreadKind.REFERENCE_ARRAY
            if (expression is IrCall && expression.symbol.owner.isArrayOfOrArrayDotOf()) return SpreadKind.PRIMITIVE_ARRAY
        }
        else -> Unit
    }
    return SpreadKind.OTHER
}

private fun IrCall.isReferenceArrayFactory(irBuiltIns: IrBuiltIns): Boolean {
    if (symbol == irBuiltIns.arrayOf) return true
    val function = symbol.owner
    return function.name == OperatorNameConventions.OF && function.parent == irBuiltIns.arrayClass.owner &&
            function.isStatic && function.hasShape(regularParameters = 1) && function.parameters[0].isVararg
}
