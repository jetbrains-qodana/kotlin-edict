package edict.examples.jsvisitor

open class JsToStringGenerationVisitor(
    protected val p: TextOutput,
    private val sourceLocationConsumer: SourceLocationConsumer = NoOpSourceLocationConsumer,
) : JsVisitor() {
    override fun visitClass(x: JsClass) {
        if (x.constructor == null && x.members.isEmpty()) {
            p.print("{}")
        } else {
            x.constructor?.let {
                it.name = null
                printConstructor(it)
            }
        }
    }

    private fun printConstructor(x: JsFunction) {
        p.print(Chars.CONSTRUCTOR)
        printFunction(x)
    }

    private fun printFunction(x: JsFunction) {
        if (x.isGenerator)
            p.print(Chars.GENERATOR)
    }

    private object Chars {
        val CONSTRUCTOR = "constructor".toCharArray()
        val GENERATOR = "*".toCharArray()
    }
}

abstract class JsVisitor {
    open fun visitClass(x: JsClass) = Unit
}

abstract class JsLiteral
class JsName
class JsFunction(var name: JsName? = null, val isGenerator: Boolean = false) : JsLiteral()
class JsClass(
    var constructor: JsFunction? = null,
    val members: MutableList<JsFunction> = mutableListOf(),
) : JsLiteral()

interface TextOutput {
    fun print(value: CharArray)
    fun print(value: CharSequence)
}

interface SourceLocationConsumer
object NoOpSourceLocationConsumer : SourceLocationConsumer
