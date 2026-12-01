package org.jetbrains.kotlin.js.backend

open class JsToStringGenerationVisitor(protected val output: TextOutput) : JsVisitor() {
    override fun visitClass(jsClass: JsClass) {
        if (jsClass.constructor == null && jsClass.members.isEmpty()) {
            output.print("{}")
            output.newline()
        } else {
            for (member in jsClass.members) {
                printClassMember(member)
                output.newline()
            }
        }
    }

    private fun printClassMember(function: JsFunction) {
        if (function.isStatic) {
            output.print("static".toCharArray())
            output.print(' ')
        }

        when {
            function.isGetter -> {
                output.print("get".toCharArray())
                output.print(' ')
            }
            function.isSetter -> {
                output.print("set".toCharArray())
                output.print(' ')
            }
        }
    }
}

abstract class JsVisitor {
    open fun visitClass(jsClass: JsClass) {}
}

class JsClass(var constructor: JsFunction? = null, val members: MutableList<JsFunction> = mutableListOf())
class JsFunction(val isStatic: Boolean, val isGetter: Boolean, val isSetter: Boolean)

interface TextOutput {
    fun print(value: CharSequence)
    fun print(value: CharArray)
    fun print(value: Char)
    fun newline()
}
