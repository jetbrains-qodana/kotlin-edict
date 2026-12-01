package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.fir.types.ConeTypeParameterLookupTag
import org.jetbrains.kotlin.fir.types.*

internal class KaFirSubstitutorProvider {
    private fun ConeKotlinType.replaceRecursiveTypeParameterWithStarProjection(
        recursiveTypeParameter: ConeTypeParameterLookupTag,
    ): ConeKotlinType = when (this) {
        is ConeIntersectionType -> mapTypes { it.replaceRecursiveTypeParameterWithStarProjection(recursiveTypeParameter) }
        else -> withArguments { projection ->
            val projectionType = projection.type ?: return@withArguments projection
            if (projectionType is ConeTypeParameterType && projectionType.lookupTag == recursiveTypeParameter) {
                ConeStarProjection
            } else {
                projection.replaceType(projectionType.replaceRecursiveTypeParameterWithStarProjection(recursiveTypeParameter))
            }
        }
    }
}
