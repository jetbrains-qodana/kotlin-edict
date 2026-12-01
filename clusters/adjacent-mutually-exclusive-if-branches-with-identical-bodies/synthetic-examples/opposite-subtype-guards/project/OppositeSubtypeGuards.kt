class TrivialConstraintTypeInferenceOracle(context: TypeSystemInferenceExtensionContext) :
    TypeSystemInferenceExtensionContext by context {

    fun isGeneratedConstraintTrivial(
        generatedConstraintType: KotlinTypeMarker,
        isSubtype: Boolean,
    ): Boolean {
        if (isSubtype && (generatedConstraintType.isNothing() || generatedConstraintType.isFlexibleNothing())) return true
        if (!isSubtype && generatedConstraintType.isNullableAny()) return true

        return false
    }
}

interface KotlinTypeMarker

interface TypeSystemInferenceExtensionContext {
    fun KotlinTypeMarker.isNothing(): Boolean
    fun KotlinTypeMarker.isFlexibleNothing(): Boolean
    fun KotlinTypeMarker.isNullableAny(): Boolean
}
