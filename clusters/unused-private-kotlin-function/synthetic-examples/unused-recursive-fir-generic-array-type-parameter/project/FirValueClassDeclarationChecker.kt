package org.jetbrains.kotlin.fir.analysis.checkers.declaration

import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactory0
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.willBecomeKotlinValueClass
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.declarations.utils.isExpect
import org.jetbrains.kotlin.fir.declarations.utils.isInner
import org.jetbrains.kotlin.fir.declarations.utils.isLocal
import org.jetbrains.kotlin.fir.declarations.utils.isValue
import org.jetbrains.kotlin.fir.isEnabled
import org.jetbrains.kotlin.fir.types.*

sealed class FirValueClassDeclarationChecker(mppKind: MppCheckerKind) : FirRegularClassChecker(mppKind) {
    object Regular : FirValueClassDeclarationChecker(MppCheckerKind.Platform) {
        context(context: CheckerContext, reporter: DiagnosticReporter)
        override fun check(declaration: FirRegularClass) {
            if (declaration.isExpect) return
            super.check(declaration)
        }
    }

    object ForExpectClass : FirValueClassDeclarationChecker(MppCheckerKind.Common) {
        context(context: CheckerContext, reporter: DiagnosticReporter)
        override fun check(declaration: FirRegularClass) {
            if (!declaration.isExpect) return
            super.check(declaration)
        }
    }

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirRegularClass) {
        val isWillBecomeValueClass = !declaration.symbol.isValue && declaration.symbol.willBecomeKotlinValueClass(context.session)
        if (!declaration.symbol.isValue && !isWillBecomeValueClass) {
            return
        }
        val supportsFullValueClasses = LanguageFeature.FullValueClasses.isEnabled()
        val valueObjectsAllowed = supportsFullValueClasses || isWillBecomeValueClass
        if (declaration.classKind != ClassKind.CLASS && !(declaration.classKind == ClassKind.OBJECT && valueObjectsAllowed)) {
            return
        }
        val kind = ValueClassKind(
            isWillBecomeValueClass = isWillBecomeValueClass,
        )

        checkPlacement(declaration, kind)
    }

    private class ValueClassKind(
        val isWillBecomeValueClass: Boolean,
    )

    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun checkPlacement(declaration: FirRegularClass, kind: ValueClassKind) {
        if (declaration.isInner || declaration.isLocal) {
            reportOn(
                declaration.source, kind.isWillBecomeValueClass,
                FirErrors.VALUE_CLASS_NOT_TOP_LEVEL, FirErrors.WILL_BECOME_VALUE_CLASS_NOT_TOP_LEVEL,
            )
        }
    }

    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun reportOn(
        source: KtSourceElement?,
        isWillBecomeValueClass: Boolean,
        valueClassFactory: KtDiagnosticFactory0,
        willBecomeValueClassFactory: KtDiagnosticFactory0,
    ) {
        if (isWillBecomeValueClass) {
            reporter.reportOn(source, willBecomeValueClassFactory)
        } else {
            reporter.reportOn(source, valueClassFactory)
        }
    }

    private fun ConeKotlinType.isGenericArrayOfTypeParameter(): Boolean {
        if (this.typeArguments.firstOrNull() is ConeStarProjection || !isArrayOrPrimitiveArray())
            return false

        val arrayElementType = arrayElementType() ?: return false
        return arrayElementType is ConeTypeParameterType ||
                arrayElementType.isGenericArrayOfTypeParameter()
    }
}
