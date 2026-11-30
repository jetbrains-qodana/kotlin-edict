package edict.examples.typeexpansion

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.resolve.SupertypeSupplier
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeClassLikeType

fun computePartialExpansion(
    type: ConeClassLikeType,
    useSiteSession: FirSession,
    supertypeSupplier: SupertypeSupplier,
): ConeClassLikeType? =
    type.fullyExpandedType(useSiteSession) { supertypeSupplier.expansionForTypeAlias(it, useSiteSession) } as? ConeClassLikeType
