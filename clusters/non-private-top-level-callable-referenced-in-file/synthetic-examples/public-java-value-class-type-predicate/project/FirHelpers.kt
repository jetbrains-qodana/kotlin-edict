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

fun ConeKotlinType.isValueClass(session: FirSession): Boolean =
    toRegularClassSymbol(session)?.isInlineOrValue == true || isJavaValueClass(session)

fun ConeKotlinType.isJavaValueClass(session: FirSession, visited: MutableSet<FirTypeParameterSymbol> = mutableSetOf()): Boolean =
    when (this) {
        is ConeFlexibleType -> lowerBound.isJavaValueClass(session, visited) ||
                isFlexiblePrimitive() && lowerBound.toRegularClassSymbol(session)?.isMappedToJavaValueClass(session) == true
        is ConeDefinitelyNotNullType -> original.isJavaValueClass(session, visited)
        is ConeIntersectionType -> intersectedTypes.any { it.isJavaValueClass(session, visited) }
        is ConeTypeParameterType ->
            visited.add(lookupTag.symbol) && lookupTag.symbol.resolvedBounds.any { it.coneType.isJavaValueClass(session, visited) }
        is ConeCapturedType -> constructor.supertypes.orEmpty().any { it.isJavaValueClass(session, visited) }
        is ConeClassLikeType -> toRegularClassSymbol(session)?.isJavaValueClass(session) == true
        is ConeUnionType, is ConeTypeVariableType, is ConeStubTypeForTypeVariableInSubtyping, is ConeIntegerLiteralType,
            -> false
    }
