// RUN_PLAIN_BOX_FUNCTION
// ISSUE: KT-90587

@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class JsExport

@JsExport
abstract class Base {
    abstract suspend fun value(x: Int): String
}

private class NamedImplementation : Base() {
    override suspend fun value(x: Int): String = "OK$x"
}

@JsExport
fun anonymous(): Base = object : Base() {
    override suspend fun value(x: Int): String = "OK$x"
}

@JsExport
fun named(): Base = NamedImplementation()

@JsExport
suspend fun callBase(base: Base): String = base.value(42)
