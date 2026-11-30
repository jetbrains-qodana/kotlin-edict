package edict.examples.expressiontype

@Target(AnnotationTarget.CLASS)
internal annotation class KaImplementationDetail

internal interface KtExpression
internal interface KaType
internal class KaFirSession

internal abstract class KaFirSessionComponent {
    abstract val analysisSessionProvider: () -> KaFirSession

    val analysisSession: KaFirSession
        get() = analysisSessionProvider()
}

@KaImplementationDetail
internal interface KaInternalsExpressionTypeProvider {
    fun expressionType(expression: KtExpression): KaType?
}

@KaImplementationDetail
internal class KaFirExpressionTypeProvider(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent(), KaInternalsExpressionTypeProvider {
    override fun expressionType(expression: KtExpression): KaType? = expression.withPsiValidityAssertion {
        expression.getExpressionTypeByPsiOrNull(noExpectedType = false, analysisSession = analysisSession)?.let { return it }

        val unwrappedElement = expression.unwrap()
        val fir = unwrappedElement.getOrBuildFir(resolutionFacade) ?: return null
        return getKtExpressionType(expression, fir)
    }

    private fun getKtExpressionType(expression: KtExpression, fir: FirElement): KaType? = TODO()
}

context(analysisSession: KaFirSession)
internal fun KtExpression.getExpressionTypeByPsiOrNull(noExpectedType: Boolean): KaType? = TODO()

context(component: KaFirSessionComponent)
internal val resolutionFacade: LLResolutionFacade
    get() = TODO()

internal interface FirElement
internal interface LLResolutionFacade

private fun KtExpression.unwrap(): KtExpression = TODO()
private fun KtExpression.getOrBuildFir(resolutionFacade: LLResolutionFacade): FirElement? = TODO()
private inline fun <R> KtExpression.withPsiValidityAssertion(action: () -> R): R = action()
