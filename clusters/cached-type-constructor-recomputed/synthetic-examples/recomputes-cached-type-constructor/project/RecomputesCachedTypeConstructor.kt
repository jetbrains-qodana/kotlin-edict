interface TypeConstructorMarker {
    fun hasRecursiveTypeParametersWithGivenSelfType(): Boolean
    fun isRecursiveTypeParameter(): Boolean
}

interface KotlinTypeMarker {
    fun typeConstructor(): TypeConstructorMarker
}

open class ConstraintSource
class DeclaredUpperBoundConstraintPosition<T> : ConstraintSource()

class ConstraintPosition(val from: ConstraintSource)

class Constraint(
    val type: KotlinTypeMarker,
    val position: ConstraintPosition,
) {
    fun hasDependencyToOtherTypeVariable(ownerTypeVariable: TypeConstructorMarker): Boolean = false
}

class VariableFixationFinder {
    private fun Constraint.isProperSelfTypeConstraint(ownerTypeVariable: TypeConstructorMarker): Boolean {
        val typeConstructor = type.typeConstructor()
        return position.from is DeclaredUpperBoundConstraintPosition<*>
            && (type.typeConstructor().hasRecursiveTypeParametersWithGivenSelfType() || typeConstructor.isRecursiveTypeParameter())
            && !hasDependencyToOtherTypeVariable(ownerTypeVariable)
    }
}
