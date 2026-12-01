package org.jetbrains.kotlin.fir.resolve

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.utils.isRichError
import org.jetbrains.kotlin.fir.symbols.impl.*
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.name.StandardClassIds

fun ConeKotlinType.isBoundedByRichError(session: FirSession): Boolean {
    if (this is ConeUnionType) return this.primaryType.isNothing
    if (isMarkedNullable) return false
    val symbol = unwrapToSimpleTypeUsingLowerBound().toSymbol(session) ?: return false
    return symbol.isBoundedByRichError(session)
}

private fun FirClassifierSymbol<*>.isBoundedByRichError(session: FirSession): Boolean {
    return when (this) {
        is FirRegularClassSymbol -> isRichError || classId == StandardClassIds.RichError
        is FirTypeAliasSymbol -> true
        is FirTypeParameterSymbol -> fir.bounds.any { bound ->
            val coneType = bound.coneTypeOrNull
                ?.withArguments { ConeStarProjection }
                ?.fullyExpandedType(session)
                ?: return true
            coneType.isBoundedByRichError(session)
        }
        is FirAnonymousObjectSymbol -> false
    }
}
