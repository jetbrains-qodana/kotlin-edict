package edict.examples.typeexpansion

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

@OptIn(ExperimentalContracts::class)
private fun ConeKotlinType.classId(session: FirSession): ClassId? {
    contract {
        returnsNotNull() implies (this@classId is ConeClassLikeType)
    }
    if (this !is ConeClassLikeType) return null
    return fullyExpandedType(session).classId
}

class ClassId

abstract class ConeClassifierLookupTag

abstract class ConeClassLikeLookupTag : ConeClassifierLookupTag() {
    abstract val classId: ClassId
}

sealed class ConeKotlinType
sealed class ConeRigidType : ConeKotlinType()
sealed class ConeSimpleKotlinType : ConeRigidType()

sealed class ConeLookupTagBasedType : ConeSimpleKotlinType() {
    abstract val lookupTag: ConeClassifierLookupTag
}

sealed class ConeClassLikeType : ConeLookupTagBasedType() {
    abstract override val lookupTag: ConeClassLikeLookupTag
}

class ConeClassLikeTypeImpl(override val lookupTag: ConeClassLikeLookupTag) : ConeClassLikeType()

class ConeUnionType(
    val primaryType: ConeKotlinType,
    val richErrorTypes: List<ConeKotlinType>,
) : ConeSimpleKotlinType()

open class ConeFlexibleType(val lowerBound: ConeRigidType, val upperBound: ConeRigidType) : ConeKotlinType()

fun ConeKotlinType.lowerBoundIfFlexible(): ConeRigidType = when (this) {
    is ConeFlexibleType -> lowerBound
    is ConeRigidType -> this
}

val ConeKotlinType.classId: ClassId?
    get() = (lowerBoundIfFlexible() as? ConeClassLikeType)?.lookupTag?.classId

val ConeClassLikeType.classId: ClassId get() = lookupTag.classId

abstract class FirTypeAlias {
    abstract val expandedConeType: ConeSimpleKotlinType?
}

abstract class FirSession {
    abstract fun findTypeAlias(lookupTag: ConeClassLikeLookupTag): FirTypeAlias?

    abstract fun expandUnionType(
        type: ConeUnionType,
        expandedConeType: (FirTypeAlias) -> ConeSimpleKotlinType?,
    ): ConeSimpleKotlinType
}

fun FirTypeAlias.expandedConeTypeWithEnsuredPhase(): ConeSimpleKotlinType? = expandedConeType

fun ConeClassLikeType.fullyExpandedType(
    useSiteSession: FirSession,
    expandedConeType: (FirTypeAlias) -> ConeSimpleKotlinType? = FirTypeAlias::expandedConeTypeWithEnsuredPhase,
): ConeSimpleKotlinType {
    val typeAlias = useSiteSession.findTypeAlias(lookupTag) ?: return this
    val directExpansionType = expandedConeType(typeAlias) ?: return this
    return directExpansionType.fullyExpandedType(useSiteSession, expandedConeType)
}

fun ConeSimpleKotlinType.fullyExpandedType(
    useSiteSession: FirSession,
    expandedConeType: (FirTypeAlias) -> ConeSimpleKotlinType? = FirTypeAlias::expandedConeTypeWithEnsuredPhase,
): ConeSimpleKotlinType = when (this) {
    is ConeClassLikeType -> fullyExpandedType(useSiteSession, expandedConeType)
    is ConeUnionType -> useSiteSession.expandUnionType(this, expandedConeType)
}
