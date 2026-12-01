package kotlin.script.experimental.jvm.jsr223

import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import kotlin.reflect.KClass
import kotlin.reflect.KVisibility

private fun findMostSpecificAccessibleInterface(valueClass: Class<*>): Pair<Class<*>, String>? {
    val candidates = LinkedHashMap<Class<*>, String>()
    val visited = HashSet<Class<*>>()
    fun collect(type: Class<*>) {
        for (iface in type.interfaces) {
            if (!visited.add(iface)) continue
            if (iface.methods.isNotEmpty()) {
                iface.renderIfAccessibleFromSnippet()?.let { candidates[iface] = it }
            }
            collect(iface)
        }
    }
    var current: Class<*>? = valueClass
    while (current != null) {
        collect(current)
        current = current.superclass
    }
    val mostSpecific = candidates.keys.singleOrNull { candidate -> candidates.keys.all { it.isAssignableFrom(candidate) } }
        ?: return null
    return mostSpecific to candidates.getValue(mostSpecific)
}

private fun Class<*>.renderIfAccessibleFromSnippet(): String? {
    if (isArray) return if (componentType.isPrimitive) kotlin.qualifiedName else "kotlin.Array<*>"
    if (isSynthetic || Proxy.isProxyClass(this)) return null
    val qualifiedName = kotlin.qualifiedName ?: return null
    if (!isParseableKotlinQualifiedName(qualifiedName)) return null
    var current: Class<*>? = this
    while (current != null) {
        if (!Modifier.isPublic(current.modifiers) || !current.isPackageExported() || !current.hasPublicKotlinVisibility()) return null
        current = current.enclosingClass
    }
    return renderBindingTypeName(qualifiedName, kotlin)
}

private fun isValidJvmUnqualifiedName(name: String): Boolean =
    name.isNotEmpty() && !name.startsWith("<") && name.none { it == '.' || it == ';' || it == '[' || it == '/' }

private fun isParseableKotlinQualifiedName(qualifiedName: String): Boolean {
    if (qualifiedName.isEmpty()) return false
    return qualifiedName.split('.').all { isValidJvmUnqualifiedName(it) }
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

private fun Class<*>.hasPublicKotlinVisibility(): Boolean {
    val metadata = getAnnotation(Metadata::class.java) ?: return true
    if (metadata.kind != 1) return false
    return runCatching { kotlin.visibility == KVisibility.PUBLIC }.getOrDefault(false)
}
