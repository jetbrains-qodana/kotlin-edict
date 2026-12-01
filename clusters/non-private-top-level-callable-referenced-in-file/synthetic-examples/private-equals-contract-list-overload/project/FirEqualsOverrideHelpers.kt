package examples.firequals

abstract class FirSession
class ScopeSession
sealed class ConeKotlinType
abstract class FirDeclaration
abstract class FirClass : FirDeclaration()
abstract class FirRegularClass : FirClass()
sealed class FirClassifierSymbol<out E : FirDeclaration>
sealed class FirClassSymbol<out C : FirClass> : FirClassifierSymbol<C>() {
    abstract val isFinal: Boolean
    abstract val isSealed: Boolean
}
class FirRegularClassSymbol(
    override val isFinal: Boolean,
    override val isSealed: Boolean,
    val fir: FirRegularClass,
) : FirClassSymbol<FirRegularClass>()

private fun collectSymbolsForType(type: ConeKotlinType, useSiteSession: FirSession): List<FirClassSymbol<*>> = TODO()
private fun FirRegularClass.getSealedClassInheritors(session: FirSession): List<ClassId> = TODO()
class ClassId
private fun ClassId.toSymbol(session: FirSession): FirClassifierSymbol<*>? = TODO()

enum class EqualsOverrideContract { UNKNOWN, TRUSTED_FOR_EXHAUSTIVENESS, SAFE_FOR_SMART_CAST }

fun computeEqualsOverrideContract(
    type: ConeKotlinType,
    session: FirSession,
    scopeSession: ScopeSession,
): EqualsOverrideContract {
    return computeEqualsOverrideContract(
        symbolsForType = collectSymbolsForType(type, session),
        session = session,
        scopeSession = scopeSession,
        visitedSymbols = mutableSetOf(),
    )
}

private fun computeEqualsOverrideContract(
    symbolsForType: List<FirClassSymbol<*>>,
    session: FirSession,
    scopeSession: ScopeSession,
    visitedSymbols: MutableSet<FirClassifierSymbol<*>>,
): EqualsOverrideContract {
    return symbolsForType.maxOfOrNull { it.computeEqualsOverrideContract(session, scopeSession, visitedSymbols) }
        ?: EqualsOverrideContract.UNKNOWN
}

private fun FirClassSymbol<*>.computeEqualsOverrideContract(
    session: FirSession,
    scopeSession: ScopeSession,
    visitedSymbols: MutableSet<FirClassifierSymbol<*>>,
): EqualsOverrideContract {
    fun FirClassSymbol<*>.computeInheritorsContract(): EqualsOverrideContract {
        if (this !is FirRegularClassSymbol) return EqualsOverrideContract.UNKNOWN
        val inheritors = fir.getSealedClassInheritors(session).map {
            it.toSymbol(session) as? FirClassSymbol<*> ?: return EqualsOverrideContract.UNKNOWN
        }
        return inheritors.minOfOrNull { computeEqualsOverrideContract(listOf(it), session, scopeSession, visitedSymbols) }
            ?: EqualsOverrideContract.SAFE_FOR_SMART_CAST
    }

    return when {
        isFinal -> getDeclaredEqualsOverrideContract(session, scopeSession)
        isSealed -> minOf(EqualsOverrideContract.TRUSTED_FOR_EXHAUSTIVENESS, computeInheritorsContract())
        else -> EqualsOverrideContract.UNKNOWN
    }
}

private fun FirClassSymbol<*>.getDeclaredEqualsOverrideContract(
    session: FirSession,
    scopeSession: ScopeSession,
): EqualsOverrideContract = TODO()
