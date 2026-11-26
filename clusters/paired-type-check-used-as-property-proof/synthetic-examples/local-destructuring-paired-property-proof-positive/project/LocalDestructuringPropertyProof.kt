private sealed interface KaType
private data class KaTypeParameterType(val jvmDescriptor: String) : KaType

private data class JavaType(val canonicalName: String) {
    fun isJavaLangObject(): Boolean = canonicalName == "java.lang.Object"
}
private data class JavaParameter(val type: JavaType)
private data class KotlinParameter(val returnType: KaType)

private fun hasErasedSignature(
    pairs: List<Pair<JavaParameter, KotlinParameter>>,
): Boolean =
    pairs.all { pair ->
        val (javaParameter, parameter) = pair
        !javaParameter.type.isJavaLangObject() ||
            parameter.returnType is KaTypeParameterType
    }