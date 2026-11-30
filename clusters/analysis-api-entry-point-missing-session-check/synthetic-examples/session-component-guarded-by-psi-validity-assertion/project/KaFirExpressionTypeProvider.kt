package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.internals.KaInternalsExpressionTypeProvider
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtExpression

@OptIn(KaImplementationDetail::class)
internal abstract class KaFirExpressionTypeProvider(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent(), KaInternalsExpressionTypeProvider {
    override fun isDefinitelyNotNull(expression: KtExpression): Boolean =
        expression.withPsiValidityAssertion { isNonNullConstant(expression) }

    private fun isNonNullConstant(expression: KtExpression): Boolean =
        expression is KtConstantExpression && expression.text != "null"
}
