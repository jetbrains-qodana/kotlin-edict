package org.jetbrains.kotlin.analysis.api.impl.base.test.cases.components.resolver

import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.fir.test.cases.components.stringRepresentation
import org.jetbrains.kotlin.analysis.api.resolution.KaSymbolResolutionAttempt
import org.jetbrains.kotlin.analysis.api.resolution.tryResolveSymbols
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.utils.printer.prettyPrint
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtExperimentalApi
import org.jetbrains.kotlin.resolution.KtResolvable
import org.jetbrains.kotlin.test.services.TestServices

abstract class AbstractResolveTest<T> : AbstractAnalysisApiBasedTest() {
    protected abstract val resolveKind: String
}

abstract class AbstractResolveByElementTest : AbstractResolveTest<KtElement>() {
    abstract fun generateResolveOutput(mainElement: KtElement, testServices: TestServices): String
}

@OptIn(KtExperimentalApi::class)
abstract class AbstractResolveSymbolTest : AbstractResolveByElementTest() {
    override val resolveKind: String get() = "symbol"

    open fun <R> analyzeSymbolElement(element: KtElement, testServices: TestServices, action: context(KaSession) () -> R): R {
        return analyzeForTest(element, action)
    }

    override fun generateResolveOutput(mainElement: KtElement, testServices: TestServices): String =
        analyzeSymbolElement(mainElement, testServices) {
            val symbolAttempt = tryResolveSymbols(mainElement)
            prettyPrint {
                val representation = stringRepresentation(symbolAttempt)
                append(representation)
            }
        }

    context(session: KaSession)
    private fun tryResolveSymbols(element: KtElement): KaSymbolResolutionAttempt? = if (element is KtResolvable) {
        element.tryResolveSymbols()
    } else {
        null
    }
}
