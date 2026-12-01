package edict.examples.provisionalalias

@ThreadSafeMutableState
class FirTypeResolverImpl(private val session: FirSession) : FirTypeResolver() {
    private val aliasedTypeExpansionGloballyDisabled: Boolean =
        !session.languageVersionSettings.getFlag(AnalysisFlags.expandTypeAliasesInTypeResolution)

    override fun resolveType(
        typeRef: FirUnionTypeRef,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean,
    ): FirTypeResolutionResult {
        val coneTypes = typeRef.types.mapTo(mutableListOf()) { component ->
            if (expandTypeAliases && aliasedTypeExpansionGloballyDisabled) {
                component.coneType.fullyExpandedType(session) {
                    supertypeSupplier.expansionForTypeAlias(it, it.symbol.sessionForExpansionOrNull(true)!!)
                }
            } else {
                component.coneType
            }
        }
        val firstType = coneTypes.first()
        val primaryType = if (!firstType.isBoundedByRichError()) {
            coneTypes.removeAt(0)
            firstType.applyIf(typeRef.isMarkedNullable) { withNullability(true, session.typeContext) }
        } else if (typeRef.isMarkedNullable) {
            StandardTypes.NullableNothing
        } else {
            StandardTypes.Nothing
        }
        val attributes = typeRef.attributes
        val unionType = ConeTypeUnifier.unify(primaryType, coneTypes, attributes, session.typeContext)
        val diagnostic = (unionType as? ConeErrorType)?.diagnostic
            ?: coneTypes.firstNotNullOfOrNull { it.errorComponentDiagnosticOrNull() }
        return FirTypeResolutionResult(
            diagnostic?.let { ConeErrorType(it, delegatedType = unionType, attributes = attributes) } ?: unionType,
            null,
        )
    }

    private fun FirTypeAliasSymbol.sessionForExpansionOrNull(expandNonLibraryTypeAlias: Boolean): FirSession? {
        val isFromLibraryDependency = moduleData.session.kind == FirSession.Kind.Library
        return when {
            isFromLibraryDependency -> moduleData.session
            !expandNonLibraryTypeAlias -> null
            else -> session
        }
    }

    private fun ConeKotlinType.isBoundedByRichError(): Boolean {
        if (this is ConeUnionType) return this.primaryType.isNothing
        val symbol = unwrapToSimpleTypeUsingLowerBound().toSymbol(session) ?: return false
        return symbol.isBoundedByRichError()
    }

    private fun FirClassifierSymbol<*>.isBoundedByRichError(): Boolean {
        return when (this) {
            is FirRegularClassSymbol -> isRichError || classId == StandardClassIds.RichError
            // Typealias should only be encountered during first round of supertype resolution.
            // We return true to not produce bogus errors. If the typealias expansion is not bounded by RichError,
            // we'll produce the errors during the second round in breakLoops.
            is FirTypeAliasSymbol -> true
            is FirTypeParameterSymbol -> fir.bounds.any {
                val coneType = it.coneTypeOrNull?.fullyExpandedType(session) ?: return@isBoundedByRichError true
                coneType.isBoundedByRichError()
            }
            is FirAnonymousObjectSymbol -> false
        }
    }

    private fun ConeKotlinType.errorComponentDiagnosticOrNull(): ConeSimpleDiagnostic? {
        return when {
            this is ConeUnionType -> when {
                !primaryType.isNothing -> ConeTypeUnifier.NonErrorComponentInNestedUnionTypeDiagnostic
                else -> null
            }
            !isBoundedByRichError() -> ConeTypeUnifier.NonErrorComponentWrongPositionInUnionTypeDiagnostic
            else -> null
        }
    }
}

@Target(AnnotationTarget.CLASS)
annotation class ThreadSafeMutableState
abstract class FirTypeResolver {
    abstract fun resolveType(typeRef: FirUnionTypeRef, supertypeSupplier: SupertypeSupplier, expandTypeAliases: Boolean): FirTypeResolutionResult
}
class FirTypeResolutionResult(val type: ConeKotlinType, val diagnostic: ConeSimpleDiagnostic?)
class FirUnionTypeRef(val types: List<FirResolvedTypeRef>, val isMarkedNullable: Boolean, val attributes: ConeAttributes)
open class FirTypeRef(val coneTypeOrNull: ConeKotlinType?)
class FirResolvedTypeRef(val coneType: ConeKotlinType) : FirTypeRef(coneType)

abstract class FirDeclaration
abstract class FirClassLikeDeclaration : FirDeclaration()
abstract class FirClass : FirClassLikeDeclaration()
class FirRegularClass(val isRichError: Boolean) : FirClass()
class FirAnonymousObject : FirClass()
class FirTypeAlias(classId: ClassId, moduleData: FirModuleData, val expandedTypeRef: FirResolvedTypeRef?) : FirClassLikeDeclaration() {
    val symbol = FirTypeAliasSymbol(this, classId, moduleData)
}
class FirTypeParameter(val bounds: List<FirTypeRef>) : FirDeclaration()
sealed class FirClassifierSymbol<out E : FirDeclaration>(val fir: E)
sealed class FirClassLikeSymbol<out D : FirClassLikeDeclaration>(fir: D, val classId: ClassId) : FirClassifierSymbol<D>(fir)
sealed class FirClassSymbol<out C : FirClass>(fir: C, classId: ClassId) : FirClassLikeSymbol<C>(fir, classId)
class FirRegularClassSymbol(fir: FirRegularClass, classId: ClassId) : FirClassSymbol<FirRegularClass>(fir, classId)
val FirRegularClassSymbol.isRichError: Boolean get() = fir.isRichError
class FirAnonymousObjectSymbol(fir: FirAnonymousObject, classId: ClassId) : FirClassSymbol<FirAnonymousObject>(fir, classId)
class FirTypeAliasSymbol(fir: FirTypeAlias, classId: ClassId, val moduleData: FirModuleData) : FirClassLikeSymbol<FirTypeAlias>(fir, classId)
class FirTypeParameterSymbol(fir: FirTypeParameter) : FirClassifierSymbol<FirTypeParameter>(fir)
class FirModuleData(val session: FirSession)
data class ClassId(val name: String)
object StandardClassIds { val RichError = ClassId("kotlin.RichError") }

class ConeAttributes
interface ConeSimpleDiagnostic
abstract class ConeKotlinType
abstract class ConeSimpleKotlinType : ConeKotlinType()
class ConeUnionType(val primaryType: ConeKotlinType, val richErrorTypes: List<ConeKotlinType>, val attributes: ConeAttributes) : ConeSimpleKotlinType()
class ConeErrorType(val diagnostic: ConeSimpleDiagnostic, val delegatedType: ConeKotlinType, val attributes: ConeAttributes) : ConeSimpleKotlinType()
object StandardTypes {
    val Nothing: ConeSimpleKotlinType = object : ConeSimpleKotlinType() {}
    val NullableNothing: ConeSimpleKotlinType = object : ConeSimpleKotlinType() {}
}
val ConeKotlinType.isNothing: Boolean get() = this === StandardTypes.Nothing

abstract class FirSession(val kind: Kind, val languageVersionSettings: LanguageVersionSettings, val typeContext: ConeTypeContext) {
    enum class Kind { Source, Library }
    abstract fun toSymbol(type: ConeSimpleKotlinType): FirClassifierSymbol<*>?
    abstract fun fullyExpandedType(type: ConeKotlinType, expansion: (FirTypeAlias) -> ConeSimpleKotlinType?): ConeKotlinType
}
class ConeFlexibleType(val lowerBound: ConeSimpleKotlinType) : ConeKotlinType()
fun ConeKotlinType.unwrapToSimpleTypeUsingLowerBound(): ConeSimpleKotlinType =
    if (this is ConeFlexibleType) lowerBound else this as ConeSimpleKotlinType
fun ConeSimpleKotlinType.toSymbol(session: FirSession): FirClassifierSymbol<*>? = session.toSymbol(this)
fun ConeKotlinType.fullyExpandedType(
    session: FirSession,
    expansion: (FirTypeAlias) -> ConeSimpleKotlinType? = { it.expandedTypeRef?.coneType as? ConeSimpleKotlinType },
): ConeKotlinType = session.fullyExpandedType(this, expansion)
fun interface SupertypeSupplier {
    fun expansionForTypeAlias(typeAlias: FirTypeAlias, session: FirSession): ConeSimpleKotlinType?
}
abstract class ConeTypeContext {
    abstract fun withNullability(type: ConeKotlinType, nullable: Boolean): ConeKotlinType
    abstract fun unify(primaryType: ConeKotlinType, errorTypes: List<ConeKotlinType>, attributes: ConeAttributes): ConeKotlinType
}
fun ConeKotlinType.withNullability(nullable: Boolean, typeContext: ConeTypeContext): ConeKotlinType = typeContext.withNullability(this, nullable)
inline fun <T> T.applyIf(condition: Boolean, transform: T.() -> T): T = if (condition) transform() else this
object ConeTypeUnifier {
    object NonErrorComponentInNestedUnionTypeDiagnostic : ConeSimpleDiagnostic
    object NonErrorComponentWrongPositionInUnionTypeDiagnostic : ConeSimpleDiagnostic
    fun unify(primaryType: ConeKotlinType, errorTypes: List<ConeKotlinType>, attributes: ConeAttributes, typeContext: ConeTypeContext): ConeKotlinType =
        typeContext.unify(primaryType, errorTypes, attributes)
}
object AnalysisFlags { object expandTypeAliasesInTypeResolution }
fun interface LanguageVersionSettings {
    fun getFlag(flag: AnalysisFlags.expandTypeAliasesInTypeResolution): Boolean
}
