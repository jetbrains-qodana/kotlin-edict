package examples.unionresolution

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.FirUnionTypeRef
import org.jetbrains.kotlin.fir.types.coneType

private fun collectUnionConstraintInputs(
    typeRef: FirUnionTypeRef,
    resolvedBound: ConeKotlinType,
    session: FirSession,
    expandTypeAliases: Boolean,
): Pair<List<ConeKotlinType>, ConeKotlinType> {
    val components = typeRef.types.map { it.coneType }
    val comparisonBound = if (expandTypeAliases) resolvedBound else resolvedBound.fullyExpandedType(session)
    return components to comparisonBound
}
