package kotlin.script.experimental.jvm.jsr223

import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import kotlin.reflect.KClass

private fun findMostSpecificAccessibleInterface(
    valueClass: Class<*>,
    hasPublicKotlinVisibility: (Class<*>) -> Boolean,
): Pair<Class<*>, String>? {
    val candidates = LinkedHashMap<Class<*>, String>()
    val visited = HashSet<Class<*>>()
    fun collect(type: Class<*>) {
        for (iface in type.interfaces) {
            if (!visited.add(iface)) continue
            if (iface.methods.isNotEmpty()) {
                iface.renderIfAccessibleFromSnippet(hasPublicKotlinVisibility)?.let { candidates[iface] = it }
            }
            collect(iface)
        }
    }
    var current: Class<*>? = valueClass
    while (current != null) {
        collect(current)
        current = current.superclass
    }
    return candidates.entries.singleOrNull { entry -> candidates.keys.all { it.isAssignableFrom(entry.key) } }?.toPair()
}

private fun Class<*>.renderIfAccessibleFromSnippet(hasPublicKotlinVisibility: (Class<*>) -> Boolean): String? {
    if (isArray) return if (componentType.isPrimitive) kotlin.qualifiedName else "kotlin.Array<*>"
    if (isSynthetic || Proxy.isProxyClass(this)) return null
    val qualifiedName = kotlin.qualifiedName?.let(::renderKotlinQualifiedName) ?: return null
    var current: Class<*>? = this
    while (current != null) {
        if (!Modifier.isPublic(current.modifiers) || !current.isPackageExported() || !hasPublicKotlinVisibility(current) || current.isDeprecatedWithError()) {
            return null
        }
        current = current.enclosingClass
    }
    return renderBindingTypeName(qualifiedName, kotlin)
}

private val NEEDS_MARKER_ENCODING_CHARS: Set<Char> =
    setOf('.', ';', '[', ']', '/', '<', '>', ':', '\\', '`', '\n', '\r')

private fun Char.isAsciiIdentifierChar(): Boolean =
    this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9' || this == '_'

private val KEYWORDS_TO_QUOTE: Set<String> = setOf(
    "as", "break", "class", "continue", "do", "dynamic", "else", "false", "for", "fun", "if", "in", "interface", "is",
    "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "typeof", "val", "var",
    "when", "while",
)

private fun renderKotlinQualifiedName(qualifiedName: String): String? {
    val segments = qualifiedName.split('.')
    if (segments.any { segment -> segment.isEmpty() || segment.any { it in NEEDS_MARKER_ENCODING_CHARS } }) return null
    return segments.joinToString(".") { segment ->
        val isPlain = segment.all { it.isAsciiIdentifierChar() } && segment[0] !in '0'..'9' && segment.any { it != '_' }
        if (isPlain && segment !in KEYWORDS_TO_QUOTE) segment else "`$segment`"
    }
}

private fun renderBindingTypeName(qualifiedName: String, kclass: KClass<*>): String? {
    val jClass = kclass.java
    var outer = jClass.enclosingGenericOwner()
    while (outer != null) {
        if (outer.typeParameters.isNotEmpty()) return null
        outer = outer.enclosingGenericOwner()
    }
    val arity = jClass.typeParameters.size
    return if (arity == 0) qualifiedName
    else (1..arity).joinToString(", ", "$qualifiedName<", ">") { "*" }
}

private fun Class<*>.enclosingGenericOwner(): Class<*>? =
    if (isMemberClass && !Modifier.isStatic(modifiers)) enclosingClass else null

private fun Class<*>.isDeprecatedWithError(): Boolean =
    getAnnotation(Deprecated::class.java)?.level.let { it == DeprecationLevel.ERROR || it == DeprecationLevel.HIDDEN }

private val classGetModuleMethod: Method? =
    runCatching { Class::class.java.getMethod("getModule") }.getOrNull()
private val moduleIsExportedMethod: Method? =
    runCatching { Class.forName("java.lang.Module").getMethod("isExported", String::class.java) }.getOrNull()

private fun Class<*>.isPackageExported(): Boolean {
    val getModule = classGetModuleMethod ?: return true
    val isExported = moduleIsExportedMethod ?: return true
    val packageName = name.substringBeforeLast('.', "")
    return runCatching { isExported.invoke(getModule.invoke(this), packageName) as Boolean }.getOrDefault(false)
}
