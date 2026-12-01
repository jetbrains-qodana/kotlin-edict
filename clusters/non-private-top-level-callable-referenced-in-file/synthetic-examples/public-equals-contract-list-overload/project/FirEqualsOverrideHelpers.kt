package examples.firequals

fun computeEqualsOverrideContract(
    type: ConeKotlinType,
    session: FirSession,
    scopeSession: ScopeSession,
    trustExpectClasses: Boolean,
): EqualsOverrideContract {
    return computeEqualsOverrideContract(
        symbolsForType = collectSymbolsForType(type, session),
        session = session,
        scopeSession = scopeSession,
        visitedSymbols = mutableSetOf(),
        trustExpectClasses = trustExpectClasses,
    )
}

fun computeEqualsOverrideContract(
    symbolsForType: List<FirClassSymbol<*>>,
    session: FirSession,
    scopeSession: ScopeSession,
    visitedSymbols: MutableSet<FirClassifierSymbol<*>>,
    trustExpectClasses: Boolean,
): EqualsOverrideContract {
    val subtypesContract = symbolsForType
        .maxOfOrNull { it.computeEqualsOverrideContract(session, scopeSession, visitedSymbols, trustExpectClasses) }
        ?: EqualsOverrideContract.UNKNOWN

    if (subtypesContract == EqualsOverrideContract.UNKNOWN) {
        return EqualsOverrideContract.UNKNOWN
    }

    val superTypes = lookupSuperTypes(
        symbolsForType,
        lookupInterfaces = false,
        deep = true,
        session,
        substituteTypes = false,
        visitedSymbols = visitedSymbols,
    )
    val superClassSymbols = superTypes.mapNotNull { it.fullyExpandedType(session).toRegularClassSymbol(session) }
    val supertypesContract = superClassSymbols.minOfOrNull {
        it.getDeclaredEqualsOverrideContract(session, scopeSession, trustExpectClasses)
    } ?: EqualsOverrideContract.SAFE_FOR_SMART_CAST

    return minOf(subtypesContract, supertypesContract)
}

private fun FirClassSymbol<*>.computeEqualsOverrideContract(
    session: FirSession,
    scopeSession: ScopeSession,
    visitedSymbols: MutableSet<FirClassifierSymbol<*>>,
    trustExpectClasses: Boolean,
): EqualsOverrideContract {
    fun FirClassSymbol<*>.computeInheritorsContract(): EqualsOverrideContract {
        if (this !is FirRegularClassSymbol) return EqualsOverrideContract.UNKNOWN
        val inheritors = fir.getSealedClassInheritors(session).map {
            it.toSymbol(session) as? FirClassSymbol<*> ?: return EqualsOverrideContract.UNKNOWN
        }
        return inheritors.minOfOrNull { computeEqualsOverrideContract(listOf(it), session, scopeSession, visitedSymbols, trustExpectClasses) }
            ?: EqualsOverrideContract.SAFE_FOR_SMART_CAST
    }

    return when {
        isFinal -> getDeclaredEqualsOverrideContract(session, scopeSession, trustExpectClasses)
        isSealed -> minOf(
            EqualsOverrideContract.TRUSTED_FOR_EXHAUSTIVENESS,
            getDeclaredEqualsOverrideContract(session, scopeSession, trustExpectClasses),
            computeInheritorsContract(),
        )
        else -> EqualsOverrideContract.UNKNOWN
    }
}

private fun FirClassSymbol<*>.getDeclaredEqualsOverrideContract(
    session: FirSession,
    scopeSession: ScopeSession,
    trustExpectClasses: Boolean,
): EqualsOverrideContract {
    if (resolvedStatus.isExpect && !trustExpectClasses) return EqualsOverrideContract.UNKNOWN
    return TODO()
}

enum class EqualsOverrideContract { UNKNOWN, TRUSTED_FOR_EXHAUSTIVENESS, SAFE_FOR_SMART_CAST }

abstract class FirSession
class ScopeSession
sealed class ConeKotlinType
sealed class ConeClassLikeType : ConeKotlinType()
abstract class FirDeclaration
abstract class FirClass : FirDeclaration()
abstract class FirRegularClass : FirClass()
sealed class FirClassifierSymbol<out Declaration : FirDeclaration>
sealed class FirClassLikeSymbol<out Declaration : FirDeclaration> : FirClassifierSymbol<Declaration>()
sealed class FirClassSymbol<out ClassDeclaration : FirClass> : FirClassLikeSymbol<ClassDeclaration>() {
    abstract val isFinal: Boolean
    abstract val isSealed: Boolean
    abstract val resolvedStatus: FirResolvedDeclarationStatus
}
class FirRegularClassSymbol(
    override val isFinal: Boolean,
    override val isSealed: Boolean,
    override val resolvedStatus: FirResolvedDeclarationStatus,
    val fir: FirRegularClass,
) : FirClassSymbol<FirRegularClass>()
interface FirResolvedDeclarationStatus { val isExpect: Boolean }
class ClassId

private fun collectSymbolsForType(type: ConeKotlinType, useSiteSession: FirSession): List<FirClassSymbol<*>> = TODO()
private fun FirRegularClass.getSealedClassInheritors(session: FirSession): List<ClassId> = TODO()
private fun ClassId.toSymbol(session: FirSession): FirClassifierSymbol<*>? = TODO()
private fun ConeClassLikeType.fullyExpandedType(useSiteSession: FirSession): ConeClassLikeType = TODO()
private fun ConeClassLikeType.toRegularClassSymbol(session: FirSession): FirRegularClassSymbol? = TODO()
private abstract class SupertypeSupplier { object Default : SupertypeSupplier() }
private fun lookupSuperTypes(
    symbols: List<FirClassSymbol<*>>,
    lookupInterfaces: Boolean,
    deep: Boolean,
    useSiteSession: FirSession,
    substituteTypes: Boolean,
    supertypeSupplier: SupertypeSupplier = SupertypeSupplier.Default,
    visitedSymbols: MutableSet<FirClassifierSymbol<*>> = mutableSetOf(),
): List<ConeClassLikeType> = TODO()
