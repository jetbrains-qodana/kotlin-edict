package edict.examples.jsvisitor

open class JsToStringGenerationVisitor(
    protected val p: TextOutput,
    private val sourceLocationConsumer: SourceLocationConsumer = NoOpSourceLocationConsumer,
) : JsVisitor() {
    companion object {
        private val CHARS_CONSTRUCTOR = "constructor".toCharArray()
        private const val CHARS_GENERATOR = '*'
    }

    private fun printConstructor(x: JsFunction) {
        p.print(CHARS_CONSTRUCTOR)
        printFunction(x)
    }

    private fun printFunction(x: JsFunction) {
        if (x.isGenerator)
            p.print(CHARS_GENERATOR)
    }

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
    fun print(value: Char)
    fun print(value: CharArray)
    fun print(value: CharSequence)
}

interface SourceLocationConsumer
object NoOpSourceLocationConsumer : SourceLocationConsumer
