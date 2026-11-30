package org.jetbrains.kotlin.fir.resolve.transformers.body.resolve

import org.jetbrains.kotlin.fir.toFirResolvedTypeRef
import org.jetbrains.kotlin.fir.declarations.*
import org.jetbrains.kotlin.fir.diagnostics.DiagnosticKind.NotASupertype
import org.jetbrains.kotlin.fir.diagnostics.ConeSimpleDiagnostic
import org.jetbrains.kotlin.fir.expressions.*
import org.jetbrains.kotlin.fir.resolve.*
import org.jetbrains.kotlin.fir.resolve.calls.ImplicitDispatchReceiverValue
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.fir.types.builder.buildErrorTypeRef

open class FirExpressionsResolveTransformer(transformer: FirAbstractBodyResolveTransformerDispatcher) :
    FirPartialBodyResolveTransformer(transformer) {
    fun transformSuperReceiver(
        superReferenceContainer: FirSuperReceiverExpression,
        containingCall: FirQualifiedAccessExpression?
    ): FirQualifiedAccessExpression {
        val superReference = superReferenceContainer.calleeReference
        val labelName = superReference.labelName
        val lastDispatchReceiver = implicitValueStorage.lastDispatchReceiver()
        val implicitReceiver =
            if (labelName != null && lastDispatchReceiver != null) {
                implicitValueStorage[labelName].singleOrNull() as? ImplicitDispatchReceiverValue
            } else {
                lastDispatchReceiver
            }

        implicitReceiver?.receiverExpression?.let {
            superReferenceContainer.replaceDispatchReceiver(it)
        }
        val superTypeRefs = implicitReceiver?.boundSymbol?.fir?.superTypeRefs
        val superTypeRef = superReference.superTypeRef
        if (containingCall == null || implicitReceiver == null || superTypeRefs.isNullOrEmpty()) {
            return superReferenceContainer
        }
        if (superTypeRef is FirResolvedTypeRef || superTypeRef is FirImplicitTypeRef) return superReferenceContainer

        components.typeResolverTransformer.withBareTypes {
            superReference.transformChildren(transformer, ContextIndependent)
        }

        val actualSuperType =
            ((superReference.superTypeRef.coneType as? ConeClassLikeType)?.fullyExpandedType() as? ConeClassLikeType)?.let { superType ->
                val classId = superType.lookupTag.classId
                val correspondingDeclaredSuperType = superTypeRefs.firstOrNull { declaredSuperType ->
                    val expandedLowerBound = declaredSuperType.coneType.fullyExpandedType().lowerBoundIfFlexible()
                    expandedLowerBound is ConeClassLikeType && expandedLowerBound.lookupTag.classId == classId
                }?.coneTypeSafe<ConeClassLikeType>()?.fullyExpandedType() ?: return@let null

                if (superType.typeArguments.isEmpty() && correspondingDeclaredSuperType.typeArguments.isNotEmpty() ||
                    superType == correspondingDeclaredSuperType
                ) {
                    correspondingDeclaredSuperType
                } else {
                    null
                }
            }
        val actualSuperTypeRef = actualSuperType?.toFirResolvedTypeRef(superTypeRef.source, superTypeRef) ?: buildErrorTypeRef {
            source = superTypeRef.source
            diagnostic = ConeSimpleDiagnostic("Not a super type", kind = NotASupertype)
            annotations = superTypeRef.annotations.toMutableList()
        }
        superReferenceContainer.resultType = actualSuperTypeRef.coneType
        superReference.replaceSuperTypeRef(actualSuperTypeRef)
        return superReferenceContainer
    }
}
