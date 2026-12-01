package edict.examples.initialsupertype

open class FirSupertypeResolverVisitor(
    private val session: FirSession,
    private val supertypeComputationSession: SupertypeComputationSession,
    @property:PrivateForInline var useSiteFile: FirFile? = null,
) : FirDefaultVisitor<Unit, Any?>() {
    @PrivateForInline
    val classDeclarationsStack: ArrayDeque<FirClass> = ArrayDeque()

    private fun resolveSpecificClassLikeSupertypes(
        classLikeDeclaration: FirClassLikeDeclaration,
        resolveSuperTypeRefs: (FirSpecificTypeResolverTransformer, TypeResolutionConfiguration) -> List<FirResolvedTypeRef>,
    ): List<FirResolvedTypeRef> {
        when (val status = supertypeComputationSession.getSupertypesComputationStatus(classLikeDeclaration)) {
            is SupertypeComputationStatus.Computed -> return status.supertypeRefs
            is SupertypeComputationStatus.Computing -> return listOf(createLoopErrorTypeRef(classLikeDeclaration))
            SupertypeComputationStatus.NotComputed -> {}
        }

        supertypeComputationSession.startComputingSupertypes(classLikeDeclaration)

        val resolvedTypesRefs = useSpecificTypeResolverOn(classLikeDeclaration, resolveSuperTypeRefs)

        supertypeComputationSession.storeSupertypes(classLikeDeclaration, resolvedTypesRefs)
        return resolvedTypesRefs
    }

    @OptIn(PrivateForInline::class)
    internal fun <T> useSpecificTypeResolverOn(
        classLikeDeclaration: FirClassLikeDeclaration,
        resolveSuperTypeRefs: (FirSpecificTypeResolverTransformer, TypeResolutionConfiguration) -> T,
    ): T {
        val scopes = prepareScopes(classLikeDeclaration, forStaticNestedClass = false)
        val transformer = FirSpecificTypeResolverTransformer(
            session,
            supertypeSupplier = supertypeComputationSession.supertypesSupplier,
            expandTypeAliases = false,
        )
        val newUseSiteFile =
            if (classLikeDeclaration.isLocal) useSiteFile
            else session.firProvider.getFirClassifierContainerFileIfAny(classLikeDeclaration.symbol)
        return resolveSuperTypeRefs(transformer, TypeResolutionConfiguration(scopes, classDeclarationsStack, newUseSiteFile))
    }

    override fun visitTypeAlias(typeAlias: FirTypeAlias, data: Any?) {
        resolveTypeAliasSupertype(typeAlias, typeAlias.expandedTypeRef, resolveRecursively = true)
    }

    fun resolveTypeAliasSupertype(
        typeAlias: FirTypeAlias,
        expandedTypeRef: FirTypeRef,
        resolveRecursively: Boolean,
    ): List<FirResolvedTypeRef> {
        if (expandedTypeRef is FirResolvedTypeRef) return listOf(expandedTypeRef)
        return resolveSpecificClassLikeSupertypes(typeAlias) { transformer, scope ->
            val resolvedTypeRef = transformer.transformTypeRef(expandedTypeRef, scope)
            if (resolveRecursively) {
                fun visitNestedTypeAliases(type: ConeTypeProjection) {
                    val lowerBound = type.type?.lowerBoundIfFlexible() ?: return
                    if (lowerBound is ConeUnionType) {
                        lowerBound.forEachUnionComponentOrSelf(::visitNestedTypeAliases)
                        return
                    }
                    val typeToCheck = lowerBound as? ConeClassLikeType ?: return
                    val symbol = typeToCheck.lookupTag.toSymbol(session)
                    if (symbol is FirTypeAliasSymbol) {
                        visitTypeAlias(symbol.fir, null)
                    } else if (symbol is FirClassLikeSymbol<*>) {
                        typeToCheck.typeArguments.forEach(::visitNestedTypeAliases)
                    }
                }
                visitNestedTypeAliases(resolvedTypeRef.coneType)
            }
            listOf(resolvedTypeRef)
        }
    }

    private fun prepareScopes(declaration: FirClassLikeDeclaration, forStaticNestedClass: Boolean): Iterable<FirScope> =
        session.firProvider.prepareScopes(declaration, forStaticNestedClass)
}

class FirSpecificTypeResolverTransformer(
    override val session: FirSession,
    private val errorTypeAsResolved: Boolean = true,
    private val resolveDeprecations: Boolean = true,
    private val supertypeSupplier: SupertypeSupplier = SupertypeSupplier.Default,
    private val expandTypeAliases: Boolean,
) : FirAbstractTreeTransformer<TypeResolutionConfiguration>(phase = FirResolvePhase.SUPER_TYPES) {
    private val typeResolver get() = session.typeResolver
    private var areBareTypesAllowed: Boolean = false
    private val isOperandOfIsOperator: Boolean = false

    override fun transformTypeRef(typeRef: FirTypeRef, data: TypeResolutionConfiguration): FirResolvedTypeRef {
        withBareTypes(allowed = false) { typeRef.transformChildren(this, data) }
        val (resolvedType) = resolveType(typeRef, data, expandTypeAliases)
        return FirResolvedTypeRef(resolvedType)
    }

    private inline fun <R> withBareTypes(allowed: Boolean, block: () -> R): R {
        val oldValue = areBareTypesAllowed
        areBareTypesAllowed = allowed
        return try {
            block()
        } finally {
            areBareTypesAllowed = oldValue
        }
    }

    private fun FirSpecificTypeResolverTransformer.resolveType(
        typeRef: FirTypeRef,
        configuration: TypeResolutionConfiguration,
        expandTypeAliases: Boolean = true,
    ): FirTypeResolutionResult = typeResolver.resolveType(
        typeRef, configuration, areBareTypesAllowed, isOperandOfIsOperator,
        resolveDeprecations, supertypeSupplier, expandTypeAliases,
    )
}

abstract class FirTypeResolver {
    /**
     * For a union, false still allows component expansion using [supertypeSupplier].
     * An expanded component can have the expansion's lookup tag and the original alias as its abbreviation.
     */
    abstract fun resolveType(
        typeRef: FirTypeRef,
        configuration: TypeResolutionConfiguration,
        areBareTypesAllowed: Boolean,
        isOperandOfIsOperator: Boolean,
        resolveDeprecations: Boolean,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean = true,
    ): FirTypeResolutionResult
}

open class SupertypeComputationSession {
    private val supertypeStatusMap = linkedMapOf<FirClassLikeDeclaration, SupertypeComputationStatus>()
    private val newClassifiersForBreakingLoops = mutableListOf<FirClassLikeDeclaration>()

    val supertypesSupplier: SupertypeSupplier = object : SupertypeSupplier() {
        override fun expansionForTypeAlias(typeAlias: FirTypeAlias, useSiteSession: FirSession): ConeSimpleKotlinType? {
            val resolvedRef = typeAlias.expandedTypeRef as? FirResolvedTypeRef
                ?: (getSupertypesComputationStatus(typeAlias) as? SupertypeComputationStatus.Computed)?.supertypeRefs?.firstOrNull()
                ?: getResolvedSuperTypeRefsForOutOfSessionDeclaration(typeAlias, useSiteSession).firstOrNull()
            return resolvedRef?.coneType?.asTypeAliasExpansionOrNull()
        }
    }

    fun getSupertypesComputationStatus(classLikeDeclaration: FirClassLikeDeclaration): SupertypeComputationStatus =
        supertypeStatusMap[classLikeDeclaration] ?: SupertypeComputationStatus.NotComputed

    fun startComputingSupertypes(classLikeDeclaration: FirClassLikeDeclaration) {
        require(supertypeStatusMap[classLikeDeclaration] == null)
        supertypeStatusMap[classLikeDeclaration] = SupertypeComputationStatus.Computing
    }

    fun storeSupertypes(classLikeDeclaration: FirClassLikeDeclaration, resolvedTypesRefs: List<FirResolvedTypeRef>) {
        require(supertypeStatusMap[classLikeDeclaration] is SupertypeComputationStatus.Computing)
        supertypeStatusMap[classLikeDeclaration] = SupertypeComputationStatus.Computed(resolvedTypesRefs)
        newClassifiersForBreakingLoops.add(classLikeDeclaration)
    }

    protected open fun getResolvedSuperTypeRefsForOutOfSessionDeclaration(
        classLikeDeclaration: FirClassLikeDeclaration,
        useSiteSession: FirSession,
    ): List<FirResolvedTypeRef> = when (classLikeDeclaration) {
        is FirClass -> classLikeDeclaration.superTypeRefs.filterIsInstance<FirResolvedTypeRef>()
        is FirTypeAlias -> listOfNotNull(classLikeDeclaration.expandedTypeRef as? FirResolvedTypeRef)
    }

    protected fun breakLoopFor(
        declaration: FirClassLikeDeclaration,
        session: FirSession,
        visited: MutableSet<FirClassLikeDeclaration>,
        looped: MutableSet<FirClassLikeDeclaration>,
        pathOrderedSet: LinkedHashSet<FirClassLikeDeclaration>,
    ) {
        require(pathOrderedSet.isEmpty())
        fun checkIsInLoop(classLikeDeclaration: FirClassLikeDeclaration?) {
            if (classLikeDeclaration == null) return
            val status = supertypeStatusMap[classLikeDeclaration]
            val supertypeRefs = if (status != null) {
                require(status is SupertypeComputationStatus.Computed)
                status.supertypeRefs
            } else {
                getResolvedSuperTypeRefsForOutOfSessionDeclaration(classLikeDeclaration, session)
            }
            if (!visited.add(classLikeDeclaration)) {
                if (classLikeDeclaration in pathOrderedSet) {
                    looped.add(classLikeDeclaration)
                    looped.addAll(pathOrderedSet.reversed().takeWhile { it != classLikeDeclaration })
                }
                return
            }
            pathOrderedSet.add(classLikeDeclaration)
            for (supertypeRef in supertypeRefs) {
                supertypeRef.coneType.forEachUnionComponentOrSelf { supertypeComponent ->
                    val componentType = supertypeComponent.lowerBoundIfFlexible() as? ConeClassLikeType ?: return@forEachUnionComponentOrSelf
                    val supertypeFir = componentType.lookupTag.toSymbol(session)?.fir
                        ?: componentType.lookupTag.toSymbol(classLikeDeclaration.moduleData.session)?.fir
                    checkIsInLoop(supertypeFir)
                }
            }
            pathOrderedSet.remove(classLikeDeclaration)
        }
        checkIsInLoop(declaration)
    }
}

abstract class SupertypeSupplier {
    abstract fun expansionForTypeAlias(typeAlias: FirTypeAlias, useSiteSession: FirSession): ConeSimpleKotlinType?

    object Default : SupertypeSupplier() {
        override fun expansionForTypeAlias(typeAlias: FirTypeAlias, useSiteSession: FirSession): ConeSimpleKotlinType? =
            (typeAlias.expandedTypeRef as? FirResolvedTypeRef)?.coneType?.asTypeAliasExpansionOrNull()
    }
}

@RequiresOptIn
annotation class PrivateForInline

enum class FirResolvePhase { SUPER_TYPES }
abstract class FirDefaultVisitor<out R, in D> { abstract fun visitTypeAlias(typeAlias: FirTypeAlias, data: D): R }
abstract class FirAbstractTreeTransformer<D>(val phase: FirResolvePhase) {
    abstract val session: FirSession
    abstract fun transformTypeRef(typeRef: FirTypeRef, data: D): FirResolvedTypeRef
}

abstract class FirTypeRef {
    open fun transformChildren(transformer: FirSpecificTypeResolverTransformer, data: TypeResolutionConfiguration) = Unit
}
open class FirResolvedTypeRef(val coneType: ConeKotlinType) : FirTypeRef()
class FirErrorTypeRef(coneType: ConeErrorType) : FirResolvedTypeRef(coneType)
data class FirTypeResolutionResult(val type: ConeKotlinType)
class TypeResolutionConfiguration(val scopes: Iterable<FirScope>, val containingClassDeclarations: List<FirClass>, val useSiteFile: FirFile?)
class FirScope
class FirFile
class FirSession(val typeResolver: FirTypeResolver, val firProvider: FirProvider)
class FirModuleData(val session: FirSession)
abstract class FirProvider {
    abstract fun getFirClassifierContainerFileIfAny(symbol: FirClassLikeSymbol<*>): FirFile?
    abstract fun prepareScopes(declaration: FirClassLikeDeclaration, forStaticNestedClass: Boolean): Iterable<FirScope>
    abstract fun getClassLikeSymbolByClassId(classId: ClassId): FirClassLikeSymbol<*>?
}
sealed class FirClassLikeDeclaration(val moduleData: FirModuleData, val isLocal: Boolean) {
    abstract val symbol: FirClassLikeSymbol<*>
}
abstract class FirClass(moduleData: FirModuleData, isLocal: Boolean) : FirClassLikeDeclaration(moduleData, isLocal) {
    abstract val superTypeRefs: List<FirTypeRef>
}
abstract class FirTypeAlias(moduleData: FirModuleData, isLocal: Boolean) : FirClassLikeDeclaration(moduleData, isLocal) {
    abstract override val symbol: FirTypeAliasSymbol
    abstract val expandedTypeRef: FirTypeRef
}
class ClassId(val name: String)
open class FirClassLikeSymbol<T : FirClassLikeDeclaration>(val fir: T, val classId: ClassId)
class FirTypeAliasSymbol(fir: FirTypeAlias, classId: ClassId) : FirClassLikeSymbol<FirTypeAlias>(fir, classId)
class ConeClassLikeLookupTag(val classId: ClassId) {
    fun toSymbol(session: FirSession): FirClassLikeSymbol<*>? = session.firProvider.getClassLikeSymbolByClassId(classId)
}
interface ConeTypeProjection { val type: ConeKotlinType? }
abstract class ConeKotlinType : ConeTypeProjection { override val type: ConeKotlinType get() = this }
abstract class ConeSimpleKotlinType : ConeKotlinType()
class ConeFlexibleType(val lowerBound: ConeSimpleKotlinType) : ConeKotlinType()
class ConeClassLikeType(
    val lookupTag: ConeClassLikeLookupTag,
    val abbreviatedType: ConeKotlinType? = null,
    val typeArguments: List<ConeTypeProjection> = emptyList(),
) : ConeSimpleKotlinType()
class ConeUnionType(val primaryType: ConeKotlinType, val richErrorTypes: List<ConeKotlinType>) : ConeSimpleKotlinType()
class ConeErrorType(val message: String, val kind: DiagnosticKind) : ConeSimpleKotlinType()

enum class DiagnosticKind { RecursiveTypealiasExpansion, LoopInSupertype }
private fun createLoopErrorTypeRef(declaration: FirClassLikeDeclaration): FirErrorTypeRef = FirErrorTypeRef(
    ConeErrorType(
        "Loop in supertype definition for ${declaration.symbol.classId}",
        if (declaration is FirTypeAlias) DiagnosticKind.RecursiveTypealiasExpansion else DiagnosticKind.LoopInSupertype,
    ),
)
private fun ConeKotlinType.lowerBoundIfFlexible(): ConeKotlinType = if (this is ConeFlexibleType) lowerBound else this
private fun ConeKotlinType.asTypeAliasExpansionOrNull(): ConeSimpleKotlinType? = when (this) {
    is ConeClassLikeType -> this
    is ConeUnionType -> this
    else -> null
}
private fun ConeKotlinType.forEachUnionComponentOrSelf(action: (ConeKotlinType) -> Unit) {
    if (this is ConeUnionType) {
        action(primaryType)
        richErrorTypes.forEach(action)
    } else {
        action(this)
    }
}

sealed interface SupertypeComputationStatus {
    data class Computed(val supertypeRefs: List<FirResolvedTypeRef>) : SupertypeComputationStatus
    object Computing : SupertypeComputationStatus
    object NotComputed : SupertypeComputationStatus
}
