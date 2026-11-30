package edict.examples.typeexpansion

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirTypeAlias
import org.jetbrains.kotlin.fir.resolve.expandedConeTypeWithEnsuredPhase
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeKotlinType

fun expandToClassLike(type: ConeKotlinType, session: FirSession): ConeClassLikeType? =
    type.fullyExpandedType(session, FirTypeAlias::expandedConeTypeWithEnsuredPhase) as? ConeClassLikeType
