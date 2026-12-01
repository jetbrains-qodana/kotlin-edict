package edict.examples.jsvisitor

open class JsToStringGenerationVisitor(
    protected val p: TextOutput,
    private val sourceLocationConsumer: SourceLocationConsumer = NoOpSourceLocationConsumer,
) : JsVisitor() {
    companion object {
        private val CHARS_STATIC = "static".toCharArray()
        private val CHARS_GET = "get".toCharArray()
        private val CHARS_SET = "set".toCharArray()
        private const val CHARS_GENERATOR = '*'
    }

    private fun printClassMember(x: JsFunction) {
        if (x.isStatic) {
            p.print(CHARS_STATIC)
            space()
        }

        when {
            x.isGetter -> {
                p.print(CHARS_GET)
                space()
            }
            x.isSetter -> {
                p.print(CHARS_SET)
                space()
            }
        }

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
            for (m in x.members) {
                printClassMember(m)
            }
        }
    }

    private fun space() {
        p.print(' ')
    }
}

abstract class JsVisitor {
    open fun visitClass(x: JsClass) = Unit
}

abstract class JsLiteral
class JsFunction(
    val isStatic: Boolean,
    val isGetter: Boolean,
    val isSetter: Boolean,
    val isGenerator: Boolean,
) : JsLiteral()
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
