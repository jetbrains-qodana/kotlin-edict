package edict.examples.supertypecycles

open class SupertypeComputationSession {
    private val supertypeStatusMap = linkedMapOf<FirClassLikeDeclaration, SupertypeComputationStatus>()

    protected fun breakLoopFor(
        declaration: FirClassLikeDeclaration,
        session: FirSession,
        visited: MutableSet<FirClassLikeDeclaration>,
        looped: MutableSet<FirClassLikeDeclaration>,
        pathOrderedSet: LinkedHashSet<FirClassLikeDeclaration>,
        localClassesNavigationInfo: LocalClassesNavigationInfo?,
    ) {
        require(pathOrderedSet.isEmpty())

        fun checkIsInLoop(
            classLikeDeclaration: FirClassLikeDeclaration?,
            wasSubtypingInvolved: Boolean,
            wereTypeArgumentsInvolved: Boolean,
        ) {
            if (classLikeDeclaration == null) return
            require(!wasSubtypingInvolved || !wereTypeArgumentsInvolved)

            val supertypeStatus = supertypeStatusMap[classLikeDeclaration]
            val supertypeRefs: List<FirResolvedTypeRef> = if (supertypeStatus != null) {
                require(supertypeStatus is SupertypeComputationStatus.Computed)
                supertypeStatus.supertypeRefs
            } else {
                getResolvedSuperTypeRefsForOutOfSessionDeclaration(classLikeDeclaration, session)
            }

            if (classLikeDeclaration in visited) {
                if (classLikeDeclaration in pathOrderedSet) {
                    looped.add(classLikeDeclaration)
                    looped.addAll(pathOrderedSet.reversed().takeWhile { element -> element != classLikeDeclaration })
                }
                return
            }

            val declarationIsAdded = pathOrderedSet.add(classLikeDeclaration)
            require(declarationIsAdded)
            visited.add(classLikeDeclaration)

            val classId = classLikeDeclaration.classId
            if (classId.isNestedClass) {
                val parentFir = when {
                    !classLikeDeclaration.isLocal ->
                        session.firProvider.getContainingClass(classLikeDeclaration.symbol)?.fir
                    localClassesNavigationInfo != null ->
                        localClassesNavigationInfo.parentForClass[classLikeDeclaration]
                    else -> error("No local class navigation info")
                }
                if (parentFir is FirClassLikeDeclaration) {
                    checkIsInLoop(parentFir, wasSubtypingInvolved, wereTypeArgumentsInvolved)
                }
            }

            val isTypeAlias = classLikeDeclaration is FirTypeAlias
            val isSubtypingCurrentlyInvolved = !isTypeAlias
            if (wereTypeArgumentsInvolved && isSubtypingCurrentlyInvolved) {
                pathOrderedSet.remove(classLikeDeclaration)
                visited.remove(classLikeDeclaration)
                return
            }

            val isSubtypingInvolved = wasSubtypingInvolved || isSubtypingCurrentlyInvolved
            for (supertypeRef in supertypeRefs) {
                if (isTypeAlias) {
                    for (annotation in supertypeRef.annotations) {
                        val resolvedType = annotation.resolvedType as? ConeClassLikeType ?: continue
                        val annotationClassLikeDeclaration = resolvedType.lookupTag.toSymbol(session)?.fir
                        checkIsInLoop(annotationClassLikeDeclaration, wasSubtypingInvolved, wereTypeArgumentsInvolved)
                    }
                }

                supertypeRef.coneType.forEachUnionComponentOrSelf { supertypeComponent ->
                    val componentType = supertypeComponent.lowerBoundIfFlexible() as? ConeClassLikeType ?: return@forEachUnionComponentOrSelf
                    val supertypeFir = componentType.lookupTag.toSymbol(session)?.fir
                        ?: componentType.lookupTag.toSymbol(classLikeDeclaration.moduleData.session)?.fir
                    checkIsInLoop(supertypeFir, isSubtypingInvolved, wereTypeArgumentsInvolved)
                }
            }

            pathOrderedSet.remove(classLikeDeclaration)
        }

        checkIsInLoop(declaration, wasSubtypingInvolved = false, wereTypeArgumentsInvolved = false)
        require(pathOrderedSet.isEmpty())
    }

    protected open fun getResolvedSuperTypeRefsForOutOfSessionDeclaration(
        classLikeDeclaration: FirClassLikeDeclaration,
        useSiteSession: FirSession,
    ): List<FirResolvedTypeRef> = when (classLikeDeclaration) {
        is FirClass -> classLikeDeclaration.superTypeRefs.filterIsInstance<FirResolvedTypeRef>()
        is FirTypeAlias -> listOfNotNull(classLikeDeclaration.expandedTypeRef as? FirResolvedTypeRef)
    }

    protected open fun updateSuperType(
        classLikeDeclaration: FirClassLikeDeclaration,
        supertypeRefs: List<FirResolvedTypeRef>,
    ) {
        supertypeStatusMap[classLikeDeclaration] = SupertypeComputationStatus.Computed(supertypeRefs)
    }

    private sealed interface SupertypeComputationStatus {
        data class Computed(val supertypeRefs: List<FirResolvedTypeRef>) : SupertypeComputationStatus
    }
}

abstract class FirDeclaration
sealed class FirClassLikeDeclaration : FirDeclaration() {
    abstract val symbol: FirClassLikeSymbol<*>
    abstract val moduleData: FirModuleData
    abstract val isLocal: Boolean
}
abstract class FirClass : FirClassLikeDeclaration() {
    abstract val superTypeRefs: List<FirTypeRef>
}
abstract class FirTypeAlias : FirClassLikeDeclaration() {
    abstract val expandedTypeRef: FirTypeRef
}
private val FirClassLikeDeclaration.classId: ClassId get() = symbol.classId
class FirClassLikeSymbol<out Declaration : FirClassLikeDeclaration>(val classId: ClassId, val fir: Declaration)
data class ClassId(val relativeName: String, val isNestedClass: Boolean)
class FirModuleData(val session: FirSession)
class LocalClassesNavigationInfo(val parentForClass: Map<FirClassLikeDeclaration, FirDeclaration>)
abstract class FirSession {
    abstract val firProvider: FirProvider
    abstract val symbolProvider: FirSymbolProvider
}
interface FirProvider {
    fun getContainingClass(symbol: FirClassLikeSymbol<*>): FirClassLikeSymbol<*>?
}
interface FirSymbolProvider {
    fun getClassLikeSymbolByClassId(classId: ClassId): FirClassLikeSymbol<*>?
}
abstract class FirTypeRef
abstract class FirResolvedTypeRef : FirTypeRef() {
    abstract val coneType: ConeKotlinType
    abstract val annotations: List<FirAnnotation>
}
class FirAnnotation(val resolvedType: ConeKotlinType)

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
class ConeTypeParameterType(override val lookupTag: ConeTypeParameterLookupTag) : ConeLookupTagBasedType()
open class ConeFlexibleType(val lowerBound: ConeRigidType, val upperBound: ConeRigidType) : ConeKotlinType()
data class ConeDefinitelyNotNullType(val original: ConeSimpleKotlinType) : ConeRigidType()
class ConeUnionType(
    val primaryType: ConeKotlinType,
    val richErrorTypes: List<ConeKotlinType>,
) : ConeSimpleKotlinType()

abstract class ConeClassifierLookupTag
class ConeTypeParameterLookupTag : ConeClassifierLookupTag()
abstract class ConeClassLikeLookupTag : ConeClassifierLookupTag() {
    abstract val classId: ClassId
}
abstract class ConeClassLikeLookupTagWithFixedSymbol : ConeClassLikeLookupTag() {
    abstract val symbol: FirClassLikeSymbol<*>
}
private fun ConeClassLikeLookupTag.toSymbol(useSiteSession: FirSession): FirClassLikeSymbol<*>? {
    if (this is ConeClassLikeLookupTagWithFixedSymbol) return symbol
    return useSiteSession.symbolProvider.getClassLikeSymbolByClassId(classId)
}

private fun ConeKotlinType.forEachUnionComponentOrSelf(action: (ConeKotlinType) -> Unit) {
    if (this is ConeUnionType) {
        action(primaryType)
        richErrorTypes.forEach(action)
    } else {
        action(this)
    }
}

private fun ConeKotlinType.lowerBoundIfFlexible(): ConeRigidType = when (this) {
    is ConeSimpleKotlinType -> this
    is ConeFlexibleType -> lowerBound
    is ConeDefinitelyNotNullType -> this
}
