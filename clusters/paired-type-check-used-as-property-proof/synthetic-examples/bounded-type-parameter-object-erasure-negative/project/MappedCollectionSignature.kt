private const val JAVA_LANG_OBJECT = "java.lang.Object"
private const val OBJECT_DESCRIPTOR = "Ljava/lang/Object;"

private sealed interface KaType

private data class KaTypeParameterType(
    val jvmDescriptor: String,
) : KaType

private fun KaType.isTypeParameterErasedToObject(): Boolean =
    this is KaTypeParameterType && jvmDescriptor == OBJECT_DESCRIPTOR

private data class JavaType(
    val canonicalName: String,
) {
    fun isJavaLangObject(): Boolean = canonicalName == JAVA_LANG_OBJECT
}

private data class JavaParameter(
    val type: JavaType,
)

private data class JavaMethod(
    val name: String,
    val parameters: List<JavaParameter>,
)

private data class KotlinParameter(
    val returnType: KaType,
)

private data class KotlinFunction(
    val parameters: List<KotlinParameter>,
)

private val erasedCollectionMethodNames = setOf("containsAll")

private fun isErasedSignature(
    javaMethod: JavaMethod,
    ownFunction: KotlinFunction,
): Boolean =
    javaMethod.name in erasedCollectionMethodNames ||
        javaMethod.parameters.zip(ownFunction.parameters)
            .takeIf { it.isNotEmpty() }
            ?.all { (javaParameter, parameter) ->
                !javaParameter.type.isJavaLangObject() ||
                    parameter.returnType.isTypeParameterErasedToObject()
            } == true

private fun boundedTypeParameterIsNotObjectErased() {
    val javaMethod = JavaMethod("get", listOf(JavaParameter(JavaType(JAVA_LANG_OBJECT))))
    val ownFunction = KotlinFunction(
        listOf(KotlinParameter(KaTypeParameterType("LRegularInterface;"))),
    )

    check(!isErasedSignature(javaMethod, ownFunction))
}