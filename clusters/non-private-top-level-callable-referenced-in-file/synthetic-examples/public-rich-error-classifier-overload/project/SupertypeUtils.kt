package org.jetbrains.kotlin.fir.resolve

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.fullyExpandedClass
import org.jetbrains.kotlin.fir.declarations.utils.isRichError
import org.jetbrains.kotlin.fir.symbols.impl.*
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.name.StandardClassIds

fun ConeKotlinType.isBoundedByRichError(session: FirSession, forBounds: Boolean = false): Boolean {
    if (this is ConeUnionType) return this.primaryType.isNothing
    val symbol = unwrapToSimpleTypeUsingLowerBound().toSymbol(session) ?: return false
    return !(forBounds && isMarkedNullable) && symbol.isBoundedByRichError(session)
}

fun FirClassifierSymbol<*>.isBoundedByRichError(session: FirSession): Boolean {
    return when (this) {
        is FirRegularClassSymbol -> isRichError || classId == StandardClassIds.RichError
        is FirTypeAliasSymbol -> true
        is FirTypeParameterSymbol -> fir.bounds.any { bound ->
            val coneType = bound.coneTypeOrNull?.let {
                it.toTypeAliasSymbol(session)?.fullyExpandedClass(session)?.defaultType() ?: it
            } ?: return true
            coneType.isBoundedByRichError(session, forBounds = true)
        }
        is FirAnonymousObjectSymbol -> false
    }
}
