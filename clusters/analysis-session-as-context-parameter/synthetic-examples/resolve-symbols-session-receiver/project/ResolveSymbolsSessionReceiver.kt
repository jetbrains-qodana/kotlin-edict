package org.jetbrains.kotlin.analysis.api.impl.base.test.cases.components.resolver

import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaSymbolResolutionAttempt
import org.jetbrains.kotlin.analysis.api.resolution.tryResolveSymbols
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtExperimentalApi
import org.jetbrains.kotlin.resolution.KtResolvable
import org.jetbrains.kotlin.test.services.TestServices

abstract class AbstractResolveByElementTest {
    protected fun <R> analyzeForTest(contextElement: KtElement, action: KaSession.() -> R): R = analyze(contextElement, action)

    abstract fun generateResolveOutput(mainElement: KtElement, testServices: TestServices): String
}

@OptIn(KtExperimentalApi::class, KaExperimentalApi::class)
abstract class AbstractResolveSymbolTest : AbstractResolveByElementTest() {
    open fun <R> analyzeSymbolElement(element: KtElement, testServices: TestServices, action: KaSession.() -> R): R {
        return analyzeForTest(element, action)
    }

    override fun generateResolveOutput(mainElement: KtElement, testServices: TestServices): String = analyzeSymbolElement(mainElement, testServices) {
        val symbolAttempt = tryResolveSymbols(mainElement)
        symbolAttempt.toString()
    }

    private fun KaSession.tryResolveSymbols(element: KtElement): KaSymbolResolutionAttempt? = if (element is KtResolvable) {
        element.tryResolveSymbols()
    } else {
        null
    }
}
