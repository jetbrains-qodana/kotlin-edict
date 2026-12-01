package examples.unionresolution

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.*
import org.jetbrains.kotlin.fir.declarations.utils.classId
import org.jetbrains.kotlin.fir.diagnostics.ConeSimpleDiagnostic
import org.jetbrains.kotlin.fir.diagnostics.DiagnosticKind
import org.jetbrains.kotlin.fir.resolve.toSymbol
import org.jetbrains.kotlin.fir.resolve.transformers.FirSupertypeResolverVisitor
import org.jetbrains.kotlin.fir.resolve.transformers.FirUnresolveTypeRefsTransformer
import org.jetbrains.kotlin.fir.resolve.transformers.SupertypeComputationSession
import org.jetbrains.kotlin.fir.resolve.transformers.SupertypeComputationStatus
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.fir.types.builder.FirErrorTypeRefBuilder
import org.jetbrains.kotlin.fir.types.impl.FirImplicitBuiltinTypeRef

private class UnionLoopSearch : SupertypeComputationSession() {
    fun breakLoopFor(declaration: FirClassLikeDeclaration, session: FirSession, supertypeResolver: FirSupertypeResolverVisitor) {
        val visited = hashSetOf<FirClassLikeDeclaration>()
        val looped = hashSetOf<FirClassLikeDeclaration>()
        val pathOrderedSet = linkedSetOf<FirClassLikeDeclaration>()

        fun checkIsInLoop(classLikeDeclaration: FirClassLikeDeclaration?, wasSubtypingInvolved: Boolean, wereTypeArgumentsInvolved: Boolean) {
            if (classLikeDeclaration == null) return
            val status = getSupertypesComputationStatus(classLikeDeclaration)
            val supertypeRefs = if (status is SupertypeComputationStatus.Computed) status.supertypeRefs
                else getResolvedSuperTypeRefsForOutOfSessionDeclaration(classLikeDeclaration, session)
            if (!visited.add(classLikeDeclaration)) {
                if (classLikeDeclaration in pathOrderedSet) {
                    looped.add(classLikeDeclaration)
                    looped.addAll(pathOrderedSet.reversed().takeWhile { it != classLikeDeclaration })
                }
                return
            }
            val isTypeAlias = classLikeDeclaration is FirTypeAlias
            if (wereTypeArgumentsInvolved && !isTypeAlias) {
                visited.remove(classLikeDeclaration)
                return
            }
            pathOrderedSet.add(classLikeDeclaration)
            val isSubtypingInvolved = wasSubtypingInvolved || !isTypeAlias
            var superTypeNeedsUpdate = false
            val resultSupertypeRefs = mutableListOf<FirResolvedTypeRef>()
            for ((index, supertypeRef) in supertypeRefs.withIndex()) {
                supertypeRef.coneType.forEachUnionComponentOrSelf { supertypeComponent ->
                    val componentType = supertypeComponent.lowerBoundIfFlexible() as? ConeClassLikeType ?: return@forEachUnionComponentOrSelf
                    val supertypeFir = componentType.lookupTag.toSymbol(session)?.fir
                        ?: componentType.lookupTag.toSymbol(classLikeDeclaration.moduleData.session)?.fir
                    checkIsInLoop(supertypeFir, isSubtypingInvolved, wereTypeArgumentsInvolved)
                }
                if (!isSubtypingInvolved) {
                    val visitedTypes = hashSetOf<ConeKotlinType>()
                    fun checkTypeArgumentsRecursively(type: ConeKotlinType) {
                        if (!visitedTypes.add(type)) return
                        for (typeArgument in type.typeArguments) {
                            typeArgument.type?.lowerBoundIfFlexible()?.forEachUnionComponentOrSelf {
                                val typeToCheck = it.lowerBoundIfFlexible() as? ConeClassLikeType ?: return@forEachUnionComponentOrSelf
                                checkIsInLoop(typeToCheck.lookupTag.toSymbol(session)?.fir, wasSubtypingInvolved, true)
                                checkTypeArgumentsRecursively(typeToCheck)
                            }
                        }
                    }
                    supertypeRef.coneType.forEachUnionComponentOrSelf(::checkTypeArgumentsRecursively)
                }
                resultSupertypeRefs.add(
                    if (classLikeDeclaration in looped && supertypeRef !is FirImplicitBuiltinTypeRef) {
                        superTypeNeedsUpdate = true
                        val builder = FirErrorTypeRefBuilder()
                        builder.diagnostic = ConeSimpleDiagnostic(
                            "Loop in supertypes involving ${classLikeDeclaration.classId}",
                            if (isTypeAlias) DiagnosticKind.RecursiveTypealiasExpansion else DiagnosticKind.LoopInSupertype,
                        )
                        builder.build()
                    } else if (supertypeRef.coneType.contains { it is ConeUnionType }) {
                        val originalTypeRef = when (classLikeDeclaration) {
                            is FirTypeAlias -> classLikeDeclaration.expandedTypeRef
                            is FirClass -> classLikeDeclaration.superTypeRefs[index]
                        }
                        if (originalTypeRef !is FirResolvedTypeRef) {
                            superTypeNeedsUpdate = true
                            supertypeResolver.useSpecificTypeResolverOn(
                                classLikeDeclaration,
                                expandUnionComponents = true,
                            ) { transformer, configuration ->
                                val unresolvedTypeRef = FirUnresolveTypeRefsTransformer.transformTypeRef(originalTypeRef, null)
                                transformer.transformTypeRef(unresolvedTypeRef, configuration)
                            }
                        } else {
                            supertypeRef
                        }
                    } else {
                        supertypeRef
                    }
                )
            }
            if (superTypeNeedsUpdate) updateSuperType(classLikeDeclaration, resultSupertypeRefs)
            pathOrderedSet.remove(classLikeDeclaration)
        }
        checkIsInLoop(declaration, wasSubtypingInvolved = false, wereTypeArgumentsInvolved = false)
    }
}
