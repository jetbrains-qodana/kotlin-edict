data class FqName(private val value: String) {
    fun asString(): String = value
}

data class JavaClass(val fields: Map<String, Int>)

class JavaImports(val staticStarImports: List<FqName>)

class JavaFileContext(val imports: JavaImports)

class JavaResolutionContext(val fileContext: JavaFileContext)

class ConstantEvaluator(
    private val resolutionContext: JavaResolutionContext,
    private val classes: Map<String, JavaClass>,
    private val externalFields: Map<Pair<String, String>, Int>,
) {
    fun resolveSimpleName(name: String): Int? {
        for (className in resolutionContext.fileContext.imports.staticStarImports) {
            val classId = resolveImportedClassName(className)
            val javaClass = classId?.let { classifierAdapterFor(it) }
            if (javaClass != null) {
                findMember(javaClass, name, mutableSetOf())?.let { return it }
            }
            resolveExternalReference(className.asString(), name)?.let { return it }
        }
        return null
    }

    private fun resolveImportedClassName(name: FqName): String? = name.asString()

    private fun classifierAdapterFor(classId: String): JavaClass? = classes[classId]

    private fun findMember(javaClass: JavaClass, name: String, visited: MutableSet<JavaClass>): Int? {
        if (!visited.add(javaClass)) return null
        return javaClass.fields[name]
    }

    private fun resolveExternalReference(className: String, name: String): Int? =
        externalFields[className to name]
}

fun resolveStarImportedConstant(): Int? {
    val imports = JavaImports(listOf(FqName("example.Constants")))
    val context = JavaResolutionContext(JavaFileContext(imports))
    return ConstantEvaluator(
        resolutionContext = context,
        classes = mapOf("example.Constants" to JavaClass(mapOf("ANSWER" to 42))),
        externalFields = emptyMap(),
    ).resolveSimpleName("ANSWER")
}