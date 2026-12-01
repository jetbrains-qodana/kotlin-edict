package examples.unionresolution

import org.jetbrains.kotlin.config.AnalysisFlags
import org.jetbrains.kotlin.fir.*
import org.jetbrains.kotlin.fir.declarations.utils.isRichError
import org.jetbrains.kotlin.fir.diagnostics.ConeSimpleDiagnostic
import org.jetbrains.kotlin.fir.resolve.*
import org.jetbrains.kotlin.fir.symbols.impl.*
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.utils.addToStdlib.applyIf

@ThreadSafeMutableState
private class FirTypeResolverImpl(private val session: FirSession) {
    private val aliasedTypeExpansionGloballyDisabled: Boolean =
        !session.languageVersionSettings.getFlag(AnalysisFlags.expandTypeAliasesInTypeResolution)

    fun resolveType(
        typeRef: FirTypeRef,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean,
    ): FirTypeResolutionResult = when (typeRef) {
        is FirUnionTypeRef -> {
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
            val attributes = typeRef.annotations.computeTypeAttributes(
                session, shouldExpandTypeAliases = true, allowExtensionFunctionType = false,
            )
            val unionType = ConeTypeUnifier.unify(primaryType, coneTypes, attributes, session.typeContext)
            val diagnostic = (unionType as? ConeErrorType)?.diagnostic
                ?: coneTypes.firstNotNullOfOrNull { it.errorComponentDiagnosticOrNull() }
            FirTypeResolutionResult(
                diagnostic?.let { ConeErrorType(it, delegatedType = unionType, attributes = attributes) } ?: unionType,
                diagnostic = null,
            )
        }
        else -> error("Expected a union type")
    }

    private fun FirTypeAliasSymbol.sessionForExpansionOrNull(expandNonLibraryTypeAlias: Boolean): FirSession? = when {
        moduleData.session.kind == FirSession.Kind.Library -> moduleData.session
        !expandNonLibraryTypeAlias -> null
        else -> session
    }

    private fun ConeKotlinType.isBoundedByRichError(): Boolean {
        if (this is ConeUnionType) return primaryType.isNothing
        val symbol = unwrapToSimpleTypeUsingLowerBound().toSymbol(session) ?: return false
        return symbol.isBoundedByRichError()
    }

    private fun FirClassifierSymbol<*>.isBoundedByRichError(): Boolean = when (this) {
        is FirRegularClassSymbol -> isRichError || classId == StandardClassIds.RichError
        is FirTypeAliasSymbol -> true
        is FirTypeParameterSymbol -> fir.bounds.any {
            val coneType = it.coneTypeOrNull?.fullyExpandedType(session) ?: return@any true
            coneType.isBoundedByRichError()
        }
        is FirAnonymousObjectSymbol -> false
    }

    private fun ConeKotlinType.errorComponentDiagnosticOrNull(): ConeSimpleDiagnostic? = when {
        this is ConeUnionType -> if (!primaryType.isNothing) ConeTypeUnifier.NonErrorComponentInNestedUnionTypeDiagnostic else null
        !isBoundedByRichError() -> ConeTypeUnifier.NonErrorComponentWrongPositionInUnionTypeDiagnostic
        else -> null
    }
}
