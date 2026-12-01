package edict.examples.unionresolution

@ThreadSafeMutableState
class FirTypeResolverImpl(private val session: FirSession) : FirTypeResolver() {
    override fun resolveType(
        typeRef: FirTypeRef,
        configuration: TypeResolutionConfiguration,
        areBareTypesAllowed: Boolean,
        isOperandOfIsOperator: Boolean,
        resolveDeprecations: Boolean,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean,
    ): FirTypeResolutionResult {
        return when (typeRef) {
            is FirResolvedTypeRef -> error("Do not resolve, resolved type-refs")
            is FirUnionTypeRef -> {
                val coneTypes = typeRef.types.mapTo(mutableListOf()) {
                    if (expandTypeAliases) {
                        it.coneType.fullyExpandedType(session)
                    } else {
                        it.coneType.fullyExpandedWith(supertypeSupplier)
                    }
                }

                val firstType = coneTypes.first()
                val primaryType = if (firstType.isNonRichError(supertypeSupplier)) {
                    coneTypes.removeAt(0)
                    firstType.applyIf(typeRef.isMarkedNullable) {
                        withNullability(true, session.typeContext)
                    }
                } else if (typeRef.isMarkedNullable) {
                    StandardTypes.NullableNothing
                } else {
                    StandardTypes.Nothing
                }
                val attributes = typeRef.annotations.computeTypeAttributes(
                    session,
                    shouldExpandTypeAliases = true,
                    allowExtensionFunctionType = false,
                )
                val unionType = ConeTypeUnifier.unify(primaryType, coneTypes, attributes, session.typeContext)
                FirTypeResolutionResult(
                    if (coneTypes.any { it.isNonRichError(supertypeSupplier) }) {
                        ConeErrorType(
                            (unionType as? ConeErrorType)?.diagnostic ?: ConeSimpleDiagnostic(
                                "Non-error component must appear first",
                                NonErrorComponentWrongPositionInUnionType,
                            ),
                            delegatedType = unionType,
                            attributes = attributes,
                        )
                    } else {
                        unionType
                    },
                    null,
                )
            }
            else -> error(typeRef.render())
        }
    }

    private fun ConeKotlinType.isNonRichError(supertypeSupplier: SupertypeSupplier): Boolean =
        session.typeContext.isNonRichError(this, session, supertypeSupplier)

    private fun FirTypeAliasSymbol.sessionForExpansionOrNull(expandNonLibraryTypeAlias: Boolean): FirSession? {
        val isFromLibraryDependency = moduleData.session.kind == FirSession.Kind.Library
        return when {
            isFromLibraryDependency -> moduleData.session
            !expandNonLibraryTypeAlias -> null
            else -> session
        }
    }

    private fun ConeKotlinType.fullyExpandedWith(supertypeSupplier: SupertypeSupplier): ConeKotlinType {
        val classLikeType = unwrapToSimpleTypeUsingLowerBound() as? ConeClassLikeType ?: return this
        val typeAliasSymbol = classLikeType.lookupTag.toSymbol(session) as? FirTypeAliasSymbol ?: return this
        val expansionSession = typeAliasSymbol.sessionForExpansionOrNull(expandNonLibraryTypeAlias = true)!!
        val directExpansionType = classLikeType.directExpansionType(expansionSession) {
            supertypeSupplier.expansionForTypeAlias(it, expansionSession)
        } ?: return this
        val expandedType = directExpansionType.fullyExpandedWith(supertypeSupplier)
        return expandedType.withAbbreviation(AbbreviatedTypeAttribute(classLikeType))
    }
}

abstract class FirTypeResolver {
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

@Target(AnnotationTarget.CLASS)
annotation class ThreadSafeMutableState

class TypeResolutionConfiguration
class FirTypeResolutionResult(val type: ConeKotlinType, val diagnostic: ConeDiagnostic?)
abstract class FirTypeRef {
    fun render(): String = toString()
}
abstract class FirUnresolvedTypeRef : FirTypeRef()
class FirResolvedTypeRef(val coneType: ConeKotlinType) : FirTypeRef()
abstract class FirUnionTypeRef : FirUnresolvedTypeRef() {
    abstract val annotations: List<FirAnnotation>
    abstract val isMarkedNullable: Boolean
    abstract val types: List<FirTypeRef>
}
private val FirTypeRef.coneType: ConeKotlinType get() = (this as FirResolvedTypeRef).coneType
class FirAnnotation

class FirSession(val kind: Kind, val typeContext: ConeTypeContext, val symbolProvider: FirSymbolProvider) {
    enum class Kind { Source, Library }
}
class FirModuleData(val session: FirSession)
abstract class FirSymbolProvider {
    abstract fun getClassLikeSymbolByClassId(classId: ClassId): FirClassLikeSymbol<*>?
}
class ClassId(val name: String)
class ConeClassLikeLookupTag(val classId: ClassId) {
    fun toSymbol(session: FirSession): FirClassLikeSymbol<*>? = session.symbolProvider.getClassLikeSymbolByClassId(classId)
}
abstract class FirClassLikeDeclaration
abstract class FirTypeAlias : FirClassLikeDeclaration()
abstract class FirClassLikeSymbol<T : FirClassLikeDeclaration>(val fir: T, val moduleData: FirModuleData)
class FirTypeAliasSymbol(fir: FirTypeAlias, moduleData: FirModuleData) : FirClassLikeSymbol<FirTypeAlias>(fir, moduleData)
abstract class SupertypeSupplier {
    abstract fun expansionForTypeAlias(typeAlias: FirTypeAlias, useSiteSession: FirSession): ConeSimpleKotlinType?
}

interface ConeDiagnostic
object NonErrorComponentWrongPositionInUnionType
class ConeSimpleDiagnostic(val message: String, val kind: NonErrorComponentWrongPositionInUnionType) : ConeDiagnostic
class AbbreviatedTypeAttribute(val coneType: ConeKotlinType)
data class ConeAttributes(val abbreviatedType: AbbreviatedTypeAttribute? = null)
abstract class ConeKotlinType {
    abstract val attributes: ConeAttributes
    abstract fun withAttributes(attributes: ConeAttributes): ConeKotlinType
}
abstract class ConeSimpleKotlinType : ConeKotlinType()
abstract class ConeFlexibleType : ConeKotlinType() { abstract val lowerBound: ConeSimpleKotlinType }
data class ConeClassLikeType(
    val lookupTag: ConeClassLikeLookupTag,
    override val attributes: ConeAttributes = ConeAttributes(),
    val isMarkedNullable: Boolean = false,
) : ConeSimpleKotlinType() {
    override fun withAttributes(attributes: ConeAttributes): ConeClassLikeType = copy(attributes = attributes)
}
data class ConeUnionType(
    val primaryType: ConeKotlinType,
    val richErrorTypes: List<ConeKotlinType>,
    override val attributes: ConeAttributes,
) : ConeSimpleKotlinType() {
    override fun withAttributes(attributes: ConeAttributes): ConeUnionType = copy(attributes = attributes)
}
data class ConeErrorType(
    val diagnostic: ConeDiagnostic,
    val delegatedType: ConeKotlinType,
    override val attributes: ConeAttributes,
) : ConeSimpleKotlinType() {
    override fun withAttributes(attributes: ConeAttributes): ConeErrorType = copy(attributes = attributes)
}
object StandardTypes {
    private val nothingTag = ConeClassLikeLookupTag(ClassId("kotlin.Nothing"))
    val Nothing = ConeClassLikeType(nothingTag)
    val NullableNothing = ConeClassLikeType(nothingTag, isMarkedNullable = true)
}

abstract class ConeTypeContext {
    abstract fun fullyExpandedType(type: ConeKotlinType, session: FirSession): ConeKotlinType
    abstract fun applyAliasUseSiteType(
        typeAlias: FirTypeAlias,
        abbreviation: ConeClassLikeType,
        expansion: ConeSimpleKotlinType,
        useSiteSession: FirSession,
    ): ConeSimpleKotlinType?
    abstract fun withNullability(type: ConeKotlinType, nullable: Boolean): ConeKotlinType
    abstract fun computeTypeAttributes(
        annotations: List<FirAnnotation>,
        session: FirSession,
        shouldExpandTypeAliases: Boolean,
        allowExtensionFunctionType: Boolean,
    ): ConeAttributes
    /** Classifies a component for diagnostics and primary-type selection without replacing the caller's component. */
    abstract fun isNonRichError(type: ConeKotlinType, session: FirSession, supplier: SupertypeSupplier): Boolean
    abstract fun unify(primaryType: ConeKotlinType, richErrorTypes: List<ConeKotlinType>, attributes: ConeAttributes): ConeKotlinType
}

object ConeTypeUnifier {
    fun unify(
        primaryType: ConeKotlinType,
        richErrorTypes: List<ConeKotlinType>,
        attributes: ConeAttributes,
        typeContext: ConeTypeContext,
    ): ConeKotlinType = typeContext.unify(primaryType, richErrorTypes, attributes)
}
private fun ConeKotlinType.unwrapToSimpleTypeUsingLowerBound(): ConeSimpleKotlinType = when (this) {
    is ConeSimpleKotlinType -> this
    is ConeFlexibleType -> lowerBound
    else -> error("Expected a simple or flexible cone type")
}
private fun ConeKotlinType.fullyExpandedType(session: FirSession): ConeKotlinType = session.typeContext.fullyExpandedType(this, session)
private fun ConeClassLikeType.directExpansionType(
    useSiteSession: FirSession,
    expandedConeType: (FirTypeAlias) -> ConeSimpleKotlinType?,
): ConeSimpleKotlinType? {
    val typeAlias = (lookupTag.toSymbol(useSiteSession) as? FirTypeAliasSymbol)?.fir ?: return null
    val directExpansion = expandedConeType(typeAlias) ?: return null
    return useSiteSession.typeContext.applyAliasUseSiteType(typeAlias, this, directExpansion, useSiteSession)
}
private fun ConeKotlinType.withAbbreviation(attribute: AbbreviatedTypeAttribute): ConeKotlinType =
    withAttributes(attributes.copy(abbreviatedType = attribute))
private fun ConeKotlinType.withNullability(nullable: Boolean, typeContext: ConeTypeContext): ConeKotlinType =
    typeContext.withNullability(this, nullable)
private fun List<FirAnnotation>.computeTypeAttributes(
    session: FirSession,
    shouldExpandTypeAliases: Boolean,
    allowExtensionFunctionType: Boolean,
): ConeAttributes = session.typeContext.computeTypeAttributes(this, session, shouldExpandTypeAliases, allowExtensionFunctionType)
private inline fun <T> T.applyIf(condition: Boolean, transform: T.() -> T): T = if (condition) transform() else this
