private const val DEFAULT = "default"

data class Type(
    val javaLangObject: Boolean = false,
    val typeParameter: Boolean = false,
    val boxedPrimitive: Boolean = false,
    val nullable: Boolean = false,
)

private fun Type.isJavaLangObject(): Boolean = javaLangObject
private fun Type.isTypeParameter(): Boolean = typeParameter
private fun Type.unboxedUnlessNullable(): Type =
    if (boxedPrimitive && !nullable) copy(boxedPrimitive = false) else this

data class Parameter(val type: Type)
data class Signature(val parameterTypes: List<Type>)
data class Method(val isDefault: Boolean) {
    fun hasModifierProperty(modifier: String): Boolean = modifier == DEFAULT && isDefault
}

class MappedCollectionStub(
    private val javaMethod: Method,
    private val methodSubstitutor: (Type) -> Type,
    private val substituteObjectWith: Type?,
    private val providedSignature: Signature?,
) {
    /**
     * Computes the type of the stub parameter mirroring [javaParameter], the parameter of [javaMethod] at [index].
     *
     * A boxed primitive is unboxed only where the stub stands for a Kotlin parameter of the element, key or value type,
     * e.g., `add(int)` and `contains(int)` in `List<Int>`, unless that type is nullable (see [unboxedUnlessNullable]).
     * JDK default methods are an exception: the mutable Kotlin collection inherits them from Java with their Java types,
     * so `Map<Int, Int>` gets `replace(Integer, Integer, Integer)`.
     */
    fun computeParameterType(javaParameter: Parameter, index: Int): Type {
        val typeFromJava = javaParameter.type
        val providedType = providedSignature?.parameterTypes?.get(index)
        val candidateType = providedType ?: substituteType(typeFromJava)
        val shouldTryToUnbox = providedType != null ||
                (typeFromJava.isJavaLangObject() && substituteObjectWith == candidateType) ||
                (typeFromJava.isTypeParameter() && !javaMethod.hasModifierProperty(DEFAULT))
        return if (shouldTryToUnbox) candidateType.unboxedUnlessNullable() else candidateType
    }

    private fun substituteType(type: Type): Type {
        val substituted = methodSubstitutor(type)
        return if (substituted.isJavaLangObject() && substituteObjectWith != null) {
            substituteObjectWith
        } else {
            substituted
        }
    }
}
