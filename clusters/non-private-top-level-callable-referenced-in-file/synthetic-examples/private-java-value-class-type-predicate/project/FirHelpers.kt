package org.jetbrains.kotlin.fir.analysis.checkers.example

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.isFlexiblePrimitive
import org.jetbrains.kotlin.fir.analysis.checkers.isMappedToPlatformValueClass as isMappedToJavaValueClass
import org.jetbrains.kotlin.fir.declarations.utils.isInlineOrValue
import org.jetbrains.kotlin.fir.isPlatformValueClass as isJavaValueClass
import org.jetbrains.kotlin.fir.resolve.symbol
import org.jetbrains.kotlin.fir.resolve.toRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirTypeParameterSymbol
import org.jetbrains.kotlin.fir.types.*

private fun ConeKotlinType.isKotlinValueClass(session: FirSession): Boolean {
    return toRegularClassSymbol(session)?.isInlineOrValue == true
}

/**
 * Whether this type is a value class type: a Kotlin inline or full value class, or a Java value class type (see [isJavaValueClassType]).
 */
fun ConeKotlinType.isValueClass(session: FirSession): Boolean =
    isKotlinValueClass(session) || isJavaValueClassType(session)

private fun ConeKotlinType.isJavaValueClassType(
    session: FirSession,
    visited: MutableSet<FirTypeParameterSymbol> = mutableSetOf(),
): Boolean =
    when (this) {
        is ConeFlexibleType -> lowerBound.isJavaValueClassType(session, visited) ||
                isFlexiblePrimitive() && lowerBound.toRegularClassSymbol(session)?.isMappedToJavaValueClass(session) == true
        is ConeDefinitelyNotNullType -> original.isJavaValueClassType(session, visited)
        is ConeIntersectionType -> intersectedTypes.any { it.isJavaValueClassType(session, visited) }
        is ConeTypeParameterType ->
            visited.add(lookupTag.symbol) && lookupTag.symbol.resolvedBounds.any { it.coneType.isJavaValueClassType(session, visited) }
        is ConeCapturedType -> constructor.supertypes.orEmpty().any { it.isJavaValueClassType(session, visited) }
        is ConeClassLikeType -> toRegularClassSymbol(session)?.isJavaValueClass(session) == true
        is ConeUnionType, is ConeTypeVariableType, is ConeStubTypeForTypeVariableInSubtyping, is ConeIntegerLiteralType,
            -> false
    }
