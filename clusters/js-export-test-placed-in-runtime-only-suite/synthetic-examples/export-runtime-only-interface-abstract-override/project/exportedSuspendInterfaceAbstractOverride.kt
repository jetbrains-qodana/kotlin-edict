// RUN_PLAIN_BOX_FUNCTION
// ISSUE: KT-90925

@Target(AnnotationTarget.CLASS)
annotation class JsExport

@JsExport
interface ValueProvider {
    suspend fun value(x: Int = 7): String
}

@JsExport
abstract class Base : ValueProvider {
    abstract override suspend fun value(x: Int): String
}

@JsExport
class Implementation : Base() {
    override suspend fun value(x: Int): String = "K" + x
}
