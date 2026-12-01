package org.jetbrains.kotlin.js.backend

open class JsToStringGenerationVisitor : JsVisitor() {
    override fun visitFunction(function: JsFunction) {
        when {
            function.isEs6Arrow -> printEs6Arrow(function)
            else -> printRegularFunction(function)
        }
    }

    private fun printEs6Arrow(function: JsFunction) {
        printFunctionParameterList(function.parameters)
    }

    private fun printRegularFunction(function: JsFunction) {
        printFunction(function)
    }

    private fun printFunction(function: JsFunction) {
        printFunctionParameterList(function.parameters)
    }

    private fun printFunctionParameterList(parameters: List<JsParameter>) {
        for (parameter in parameters) {
            accept(parameter)
        }
    }
}

abstract class JsVisitor {
    open fun visitFunction(function: JsFunction) {}

    open fun <T : JsNode?> accept(node: T) {
        node?.accept(this)
    }
}

interface JsNode {
    fun accept(visitor: JsVisitor)
}

class JsParameter : JsNode {
    override fun accept(visitor: JsVisitor) {}
}

class JsFunction(val parameters: MutableList<JsParameter>, val isEs6Arrow: Boolean)
