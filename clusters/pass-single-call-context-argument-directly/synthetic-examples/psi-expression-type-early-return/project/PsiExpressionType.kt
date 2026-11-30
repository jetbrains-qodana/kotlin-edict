@KaImplementationDetail
internal class KaFirExpressionTypeProvider(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent(), KaInternalsExpressionTypeProvider {

    override fun expressionType(expression: KtExpression): KaType? = expression.withPsiValidityAssertion {
        context(analysisSession) { expression.getExpressionTypeByPsiOrNull(noExpectedType = false) }?.let { return it }

        val unwrappedElement = expression.unwrap()
        val assignmentExpression = unwrappedElement.getAssignmentByLHS()
        if (assignmentExpression != null) {
            val fir = assignmentExpression.getOrBuildFir(resolutionFacade)
            if (fir != null) {
                return getAssignmentLhsType(
                    lhsExpression = expression,
                    fir = fir,
                    isAugmented = assignmentExpression.operationToken != KtTokens.EQ,
                )
            }
        }

        val fir = unwrappedElement.getOrBuildFir(resolutionFacade) ?: return null
        return getKtExpressionType(expression, fir)
    }

    private fun getKtExpressionType(expression: KtExpression, fir: FirElement): KaType? = error("FIR type resolution omitted")

    private fun getAssignmentLhsType(lhsExpression: KtExpression, fir: FirElement, isAugmented: Boolean): KaType? =
        error("FIR assignment type resolution omitted")
}

@RequiresOptIn
annotation class KaImplementationDetail

@KaImplementationDetail
@SubclassOptInRequired(KaImplementationDetail::class)
interface KaInternalsExpressionTypeProvider {
    fun expressionType(expression: KtExpression): KaType?
}

internal abstract class KaFirSessionComponent {
    abstract val analysisSessionProvider: () -> KaFirSession
    val analysisSession: KaFirSession get() = analysisSessionProvider()
}

internal abstract class KaFirSession(val resolutionFacade: LLResolutionFacade) {
    abstract fun assertIsValidAndAccessible()
    abstract fun checkPsiValidity(element: PsiElement)
}

context(component: KaFirSessionComponent)
internal val resolutionFacade: LLResolutionFacade get() = component.analysisSession.resolutionFacade

@JvmName("withPsiValidityAssertionAsReceiver")
context(component: KaFirSessionComponent)
internal inline fun <R> PsiElement?.withPsiValidityAssertion(builder: () -> R): R {
    component.analysisSession.assertIsValidAndAccessible()
    if (this != null) component.analysisSession.checkPsiValidity(this)
    return builder()
}

interface PsiElement
interface KtElement : PsiElement
interface KtExpression : KtElement
interface KtBinaryExpression : KtExpression {
    val operationToken: KtSingleValueToken
}

class KtSingleValueToken
object KtTokens { val EQ = KtSingleValueToken() }
interface FirElement
interface KaType
class LLResolutionFacade

context(analysisSession: KaFirSession)
internal fun KtExpression.getExpressionTypeByPsiOrNull(noExpectedType: Boolean): KaType? = error("PSI type inference omitted")

internal fun KtExpression.unwrap(): KtExpression = error("PSI unwrapping omitted")
internal fun KtExpression.getAssignmentByLHS(): KtBinaryExpression? = error("PSI assignment lookup omitted")
fun KtElement.getOrBuildFir(resolutionFacade: LLResolutionFacade): FirElement? = error("FIR construction omitted")
