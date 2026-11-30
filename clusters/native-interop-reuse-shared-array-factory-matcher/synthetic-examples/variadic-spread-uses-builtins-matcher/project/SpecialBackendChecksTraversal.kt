package org.jetbrains.kotlin.backend.konan.lower

import org.jetbrains.kotlin.backend.common.ir.PreSerializationNativeSymbols
import org.jetbrains.kotlin.backend.konan.driver.NativePhaseContext
import org.jetbrains.kotlin.backend.konan.reportCompilationError
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.declarations.IrVariable
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrGetValue
import org.jetbrains.kotlin.ir.expressions.IrSpreadElement
import org.jetbrains.kotlin.ir.expressions.IrVararg
import org.jetbrains.kotlin.ir.expressions.IrVarargElement
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.util.hasShape
import org.jetbrains.kotlin.ir.util.isStatic
import org.jetbrains.kotlin.ir.util.isVararg
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.util.OperatorNameConventions

private class BackendChecker(
    private val context: NativePhaseContext,
    val symbols: PreSerializationNativeSymbols,
    val irBuiltIns: IrBuiltIns,
    private val irFile: IrFile,
) : IrVisitorVoid() {
    fun reportError(location: IrElement, message: String): Nothing =
            context.reportCompilationError(message, irFile, location)
}

private fun BackendChecker.checkCanUnwrapVariadicArguments(elements: List<IrVarargElement>, isObjCMethod: Boolean) {
    for (element in elements) when (element) {
        is IrExpression ->
            checkCanMapCalleeFunctionParameter(element.type, isObjCMethod, variadic = true, parameter = null, argument = element)
        is IrSpreadElement -> {
            val expression = element.expression
            if (expression is IrCall && expression.isVariadicSpreadArrayFactory(irBuiltIns))
                checkCanHandleArgumentForVarargParameter(expression.arguments[0], isObjCMethod)
            else
                reportError(element, "When calling variadic " +
                        (if (isObjCMethod) "Objective-C methods, " else "C functions, ") +
                        "the spread operator is supported only for '*[...]', '*arrayOf(...)', or '*Array.of(...)'.")
        }
    }
}

private fun IrCall.isVariadicSpreadArrayFactory(irBuiltIns: IrBuiltIns): Boolean {
    if (symbol == irBuiltIns.arrayOf) return true
    val function = symbol.owner
    return function.name == OperatorNameConventions.OF && function.parent == irBuiltIns.arrayClass.owner &&
            function.isStatic && function.hasShape(regularParameters = 1) && function.parameters[0].isVararg
}

private fun BackendChecker.checkCanHandleArgumentForVarargParameter(argument: IrExpression?, isObjCMethod: Boolean) {
    when (argument) {
        is IrVararg -> checkCanUnwrapVariadicArguments(argument.elements, isObjCMethod)
        is IrGetValue -> {
            val variable = argument.symbol.owner
            if (variable is IrVariable && variable.origin == IrDeclarationOrigin.IR_TEMPORARY_VARIABLE && !variable.isVar)
                checkCanUnwrapVariadicArguments((variable.initializer as IrVararg).elements, isObjCMethod)
        }
    }
}

private fun BackendChecker.checkCanMapCalleeFunctionParameter(
    type: IrType,
    isObjCMethod: Boolean,
    variadic: Boolean,
    parameter: IrValueParameter?,
    argument: IrExpression,
) = Unit
