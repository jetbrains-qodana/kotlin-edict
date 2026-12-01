package examples.unionresolution

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirClassLikeDeclaration
import org.jetbrains.kotlin.fir.declarations.FirTypeAlias
import org.jetbrains.kotlin.fir.declarations.utils.classId
import org.jetbrains.kotlin.fir.diagnostics.ConeSimpleDiagnostic
import org.jetbrains.kotlin.fir.diagnostics.DiagnosticKind
import org.jetbrains.kotlin.fir.resolve.ScopeSession
import org.jetbrains.kotlin.fir.resolve.TypeResolutionConfiguration
import org.jetbrains.kotlin.fir.resolve.transformers.FirSpecificTypeResolverTransformer
import org.jetbrains.kotlin.fir.resolve.transformers.FirSupertypeResolverVisitor
import org.jetbrains.kotlin.fir.resolve.transformers.SupertypeComputationSession
import org.jetbrains.kotlin.fir.resolve.transformers.SupertypeComputationStatus
import org.jetbrains.kotlin.fir.types.FirResolvedTypeRef
import org.jetbrains.kotlin.fir.types.FirTypeRef
import org.jetbrains.kotlin.fir.types.builder.FirErrorTypeRefBuilder

private open class InitialSupertypeResolution(
    session: FirSession,
    private val supertypeComputationSession: SupertypeComputationSession,
    scopeSession: ScopeSession,
) : FirSupertypeResolverVisitor(session, supertypeComputationSession, scopeSession) {
    private fun resolveSpecificClassLikeSupertypes(
        classLikeDeclaration: FirClassLikeDeclaration,
        resolveSuperTypeRefs: (FirSpecificTypeResolverTransformer, TypeResolutionConfiguration) -> List<FirResolvedTypeRef>,
    ): List<FirResolvedTypeRef> {
        when (val status = supertypeComputationSession.getSupertypesComputationStatus(classLikeDeclaration)) {
            is SupertypeComputationStatus.Computed -> return status.supertypeRefs
            is SupertypeComputationStatus.Computing -> {
                val builder = FirErrorTypeRefBuilder()
                builder.source = classLikeDeclaration.source
                builder.diagnostic = ConeSimpleDiagnostic(
                    "Loop in supertype definition for ${classLikeDeclaration.classId}",
                    if (classLikeDeclaration is FirTypeAlias) DiagnosticKind.RecursiveTypealiasExpansion else DiagnosticKind.LoopInSupertype,
                )
                return listOf(builder.build())
            }
            SupertypeComputationStatus.NotComputed -> {}
        }
        supertypeComputationSession.startComputingSupertypes(classLikeDeclaration)
        val resolvedTypesRefs = useSpecificTypeResolverOn(classLikeDeclaration, expandUnionComponents = false, resolveSuperTypeRefs)
        supertypeComputationSession.storeSupertypes(classLikeDeclaration, resolvedTypesRefs)
        return resolvedTypesRefs
    }

    fun resolveTypeAliasSupertype(typeAlias: FirTypeAlias, expandedTypeRef: FirTypeRef): List<FirResolvedTypeRef> {
        if (expandedTypeRef is FirResolvedTypeRef) return listOf(expandedTypeRef)
        return resolveSpecificClassLikeSupertypes(typeAlias) { transformer, scope ->
            listOf(transformer.transformTypeRef(expandedTypeRef, scope))
        }
    }
}
