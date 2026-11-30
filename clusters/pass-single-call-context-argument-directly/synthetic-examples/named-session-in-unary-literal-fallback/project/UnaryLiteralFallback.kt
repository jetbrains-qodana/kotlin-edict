interface PsiElement {
    val parent: PsiElement?
}

interface KtElement : PsiElement
open class KtPrefixExpression(override val parent: PsiElement?) : KtElement
open class KtUserType(override val parent: PsiElement?) : KtElement
class KtTypeReference(override val parent: PsiElement?) : KtElement
class KtDotQualifiedExpression(override val parent: PsiElement?) : KtElement
open class KtNullableType(override val parent: PsiElement?) : KtElement
interface FirElement
abstract class FirSession

internal fun interface LLElementMapper : (KtElement) -> FirElement?

internal class KtToFirMapping(private val elementMapper: LLElementMapper) {
    companion object {
        context(session: FirSession)
        private fun fakeCallForIntLiteralWithUnaryExpression(
            expression: KtPrefixExpression,
            mapping: Map<KtElement, FirElement>,
        ): FirElement? = error("FIR call construction omitted")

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
                current = current.parent
            }

            return when (current) {
                is KtPrefixExpression ->
                    fakeCallForIntLiteralWithUnaryExpression(
                        expression = current,
                        mapping = mapping,
                        session = session,
                    )
                else -> null
            }
        }
    }
}
