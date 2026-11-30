open class SupertypeComputationSession {
    protected fun breakLoopFor(
        declaration: FirClassLikeDeclaration,
        session: FirSession,
        visited: MutableSet<FirClassLikeDeclaration>,
    ) {
        fun checkIsInLoop(
            classLikeDeclaration: FirClassLikeDeclaration?,
            wasSubtypingInvolved: Boolean,
            wereTypeArgumentsInvolved: Boolean,
        ) {
            if (classLikeDeclaration == null || !visited.add(classLikeDeclaration)) return
            val supertypeRefs: List<FirResolvedTypeRef> = classLikeDeclaration.supertypeRefs
            val isSubtypingCurrentlyInvolved = classLikeDeclaration !is FirTypeAlias
            val isSubtypingInvolved = wasSubtypingInvolved || isSubtypingCurrentlyInvolved
            for (supertypeRef in supertypeRefs) {
                supertypeRef.coneType.forEachUnionComponentOrSelf { supertypeComponent ->
                    val componentType =
                        supertypeComponent.lowerBoundIfFlexible() as? ConeClassLikeType ?: return@forEachUnionComponentOrSelf
                    val supertypeFir = componentType.lookupTag.toSymbol(session)?.fir
                        ?: componentType.lookupTag.toSymbol(classLikeDeclaration.moduleData.session)?.fir
                    checkIsInLoop(supertypeFir, isSubtypingInvolved, wereTypeArgumentsInvolved)
                }
            }
        }
        checkIsInLoop(declaration, false, false)
    }
}

abstract class FirClassLikeDeclaration {
    abstract val supertypeRefs: List<FirResolvedTypeRef>
    abstract val moduleData: FirModuleData
}
abstract class FirTypeAlias : FirClassLikeDeclaration()
abstract class FirResolvedTypeRef {
    abstract val coneType: ConeKotlinType
}
abstract class FirSession {
    abstract fun resolve(tag: ConeClassLikeLookupTag): FirClassLikeSymbol<*>?
}
class FirModuleData(val session: FirSession)
class FirClassLikeSymbol<out D : FirClassLikeDeclaration>(val fir: D)
abstract class ConeClassLikeLookupTag
fun ConeClassLikeLookupTag.toSymbol(session: FirSession): FirClassLikeSymbol<*>? = session.resolve(this)

sealed class ConeKotlinType
sealed class ConeRigidType : ConeKotlinType()
sealed class ConeSimpleKotlinType : ConeRigidType()
sealed class ConeLookupTagBasedType : ConeSimpleKotlinType()
sealed class ConeClassLikeType : ConeLookupTagBasedType() {
    abstract val lookupTag: ConeClassLikeLookupTag
}
open class ConeFlexibleType(val lowerBound: ConeRigidType) : ConeKotlinType()
class ConeDefinitelyNotNullType : ConeRigidType()
class ConeUnionType(val primaryType: ConeKotlinType, val richErrorTypes: List<ConeKotlinType>) : ConeSimpleKotlinType()

fun ConeKotlinType.forEachUnionComponentOrSelf(action: (ConeKotlinType) -> Unit) {
    if (this is ConeUnionType) {
        action(primaryType)
        richErrorTypes.forEach(action)
    } else {
        action(this)
    }
}

fun ConeKotlinType.lowerBoundIfFlexible(): ConeRigidType = when (this) {
    is ConeSimpleKotlinType -> this
    is ConeFlexibleType -> lowerBound
    is ConeDefinitelyNotNullType -> this
}
