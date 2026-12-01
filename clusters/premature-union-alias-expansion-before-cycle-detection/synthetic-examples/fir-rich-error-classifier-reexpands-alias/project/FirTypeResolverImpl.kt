package org.jetbrains.kotlin.fir.resolve.providers.impl

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.ThreadSafeMutableState
import org.jetbrains.kotlin.fir.declarations.utils.isRichError
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirResolvedQualifier
import org.jetbrains.kotlin.fir.resolve.*
import org.jetbrains.kotlin.fir.symbols.impl.*
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.name.StandardClassIds

@ThreadSafeMutableState
class FirTypeResolverImpl(private val session: FirSession) : FirTypeResolver() {
    private fun ConeKotlinType.isNonRichError(supertypeSupplier: SupertypeSupplier): Boolean {
        val expandedType = fullyExpandedWith(supertypeSupplier)
        if (expandedType is ConeUnionType) return !expandedType.primaryType.isNothing
        val symbol = expandedType.unwrapToSimpleTypeUsingLowerBound().toSymbol(session) ?: return false
        return !symbol.isBoundedByRichError(supertypeSupplier)
    }

    private fun FirClassifierSymbol<*>.isBoundedByRichError(supertypeSupplier: SupertypeSupplier): Boolean {
        return when (this) {
            is FirRegularClassSymbol -> isRichError || classId == StandardClassIds.RichError
            is FirTypeAliasSymbol -> {
                val expansionSession = sessionForExpansionOrNull(expandNonLibraryTypeAlias = true)!!
                supertypeSupplier.expansionForTypeAlias(fir, expansionSession)?.isNonRichError(supertypeSupplier) != false
            }
            is FirTypeParameterSymbol -> fir.bounds.any {
                val coneType = it.coneTypeOrNull ?: return@any true
                if (coneType is ConeUnionType) {
                    coneType.primaryType.isNothing
                } else {
                    !coneType.isNonRichError(supertypeSupplier)
                }
            }
            is FirAnonymousObjectSymbol -> false
        }
    }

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

    override fun resolveType(
        typeRef: FirTypeRef,
        configuration: TypeResolutionConfiguration,
        areBareTypesAllowed: Boolean,
        isOperandOfIsOperator: Boolean,
        resolveDeprecations: Boolean,
        supertypeSupplier: SupertypeSupplier,
        expandTypeAliases: Boolean,
    ): FirTypeResolutionResult = TODO()

    override fun resolveTypeOnDoubleColonLhs(
        qualifier: FirResolvedQualifier,
        configuration: TypeResolutionConfiguration,
    ): CallableReferenceLhsAsType? = TODO()

    override fun resolveEqualityBoundTypeOrNull(
        getClassLhs: FirExpression,
        configuration: TypeResolutionConfiguration,
    ): ConeKotlinType? = TODO()
}
