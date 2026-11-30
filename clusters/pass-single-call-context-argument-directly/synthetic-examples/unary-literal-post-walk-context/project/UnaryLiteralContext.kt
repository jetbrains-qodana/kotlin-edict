package org.jetbrains.kotlin.analysis.low.level.api.fir.file.structure.example

import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCallOrigin
import org.jetbrains.kotlin.fir.expressions.builder.buildFunctionCall
import org.jetbrains.kotlin.fir.references.builder.buildResolvedNamedReference
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.fir.types.toRegularClassSymbol
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.psi.psiUtil.unwrapParenthesesLabelsAndAnnotations
import org.jetbrains.kotlin.toKtPsiSourceElement
import org.jetbrains.kotlin.util.OperatorNameConventions

internal class KtToFirMapping {
    companion object {
        context(session: FirSession)
        private fun findIntMember(name: Name): FirNamedFunctionSymbol? {
            return session.builtinTypes.intType.toRegularClassSymbol(session)?.fir?.declarations?.singleOrNull {
                it is FirNamedFunction && it.name == name
            }?.symbol as? FirNamedFunctionSymbol
        }

        context(session: FirSession)
        private fun fakeCallForIntLiteralWithUnaryExpression(
            expression: KtPrefixExpression,
            mapping: Map<KtElement, FirElement>,
        ): FirElement? {
            val operatorExpression = expression.operationReference
            val operatorName = when (operatorExpression.getReferencedNameElementType()) {
                KtTokens.PLUS -> OperatorNameConventions.UNARY_PLUS
                KtTokens.MINUS -> OperatorNameConventions.UNARY_MINUS
                else -> null
            } ?: return null

            val baseExpression = expression.baseExpression?.unwrapParenthesesLabelsAndAnnotations() as? KtElement ?: return null
            val firReceiver = firReceiverForUnaryIntLiteral(baseExpression, mapping) ?: return null
            val operatorSymbol = findIntMember(operatorName) ?: return null
            return buildFunctionCall {
                source = expression.toKtPsiSourceElement()
                origin = FirFunctionCallOrigin.Operator
                calleeReference = buildResolvedNamedReference {
                    source = operatorExpression.toKtPsiSourceElement()
                    name = operatorName
                    resolvedSymbol = operatorSymbol
                }

                dispatchReceiver = firReceiver
                explicitReceiver = firReceiver

                coneTypeOrNull = firReceiver.resolvedType
            }
        }

        context(session: FirSession)
        private fun firReceiverForUnaryIntLiteral(
            operand: KtElement,
            mapping: Map<KtElement, FirElement>,
        ): FirExpression? {
            val fir = mapping[operand]
                ?: (operand as? KtPrefixExpression)?.let { fakeCallForIntLiteralWithUnaryExpression(it, mapping) }

            return fir as? FirExpression
        }

        fun getFir(element: KtElement, session: FirSession, mapping: Map<KtElement, FirElement>): FirElement? {
            var current: PsiElement? = element
            while (
                current == element ||
                current is KtUserType ||
                current is KtTypeReference ||
                current is KtDotQualifiedExpression ||
                current is KtNullableType
            ) {
                if (current is KtElement) mapping[current]?.let { return it }
                when (current) {
                    is KtPrefixExpression -> {
                        fakeCallForIntLiteralWithUnaryExpression(
                            expression = current,
                            mapping = mapping,
                            session = session,
                        )?.let { return it }
                    }
                }

                current = current.parent
            }

            return when (current) {
                is KtPrefixExpression -> context(session) {
                    fakeCallForIntLiteralWithUnaryExpression(
                        expression = current,
                        mapping = mapping,
                    )
                }
                else -> null
            }
        }
    }
}
