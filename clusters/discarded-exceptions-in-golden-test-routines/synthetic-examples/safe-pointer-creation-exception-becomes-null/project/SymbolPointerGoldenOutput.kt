abstract class AbstractSymbolTest : AbstractAnalysisApiBasedTest() {
    private fun doTestByMainFile(
        mainFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
        disablePsiBasedLogic: Boolean,
    ) {
        fun safePointer(ktSymbol: KaSymbol): KaSymbolPointer<*>? = when {
            else -> ktSymbol.runCatching {
                createPointerForTest(disablePsiBasedLogic = disablePsiBasedLogic)
            }.getOrNull()?.also {
                assertSymbolPointer(it, testServices)
            }
        }

        val directives = mainModule.testModule.directives
        val pointersWithRendered = analyzeForTest(mainFile) {
            collectSymbols(mainFile, testServices).symbols.map { symbol ->
                PointerWithRenderedSymbol(
                    pointer = safePointer(symbol),
                    rendered = renderSymbolForComparison(symbol, directives),
                    psiOnly = symbol.supportsOnlyPsiBasedPointersByDesign,
                )
            }
        }
        restoreSymbolsInOtherReadActionAndCompareResults(mainFile, pointersWithRendered, disablePsiBasedLogic)
    }

    override fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices) {
        doTestByMainFile(mainFile, mainModule, testServices, disablePsiBasedLogic = false)
        if (configurator.analysisApiMode == AnalysisApiMode.Ide) {
            doTestByMainFile(mainFile, mainModule, testServices, disablePsiBasedLogic = true)
        }
    }

    context(_: KaSession)
    abstract fun collectSymbols(ktFile: KtFile, testServices: TestServices): SymbolsData

    private fun KaSymbol.createPointerForTest(disablePsiBasedLogic: Boolean): KaSymbolPointer<*> =
        KaFirPsiSymbolPointer.withDisabledPsiBasedPointers(disable = disablePsiBasedLogic) { createPointer() }

    private fun assertSymbolPointer(pointer: KaSymbolPointer<*>, testServices: TestServices) {
        testServices.assertions.assertTrue(value = pointer.pointsToTheSameSymbolAs(pointer)) {
            "The symbol is not equal to itself: ${pointer::class}"
        }
    }

    private fun restoreSymbolsInOtherReadActionAndCompareResults(
        ktFile: KtFile,
        pointersWithRendered: List<PointerWithRenderedSymbol>,
        disablePsiBasedLogic: Boolean,
    ) {
        val nonRestoredSymbols = mutableListOf<String>()
        analyzeForTest(ktFile) {
            pointersWithRendered.forEach { (pointer, expectedRender, _, psiOnly) ->
                fun addNonRestoredSymbol() {
                    if (!psiOnly || !disablePsiBasedLogic) {
                        nonRestoredSymbols += expectedRender
                    }
                }

                val restored = pointer?.let { restoreSymbol(it, disablePsiBasedLogic) }
                if (restored == null) addNonRestoredSymbol()
            }
        }
        val variantChain = if (disablePsiBasedLogic) {
            configurator.testPrefixes.withAdditionalVariant("nonPsi")
        } else {
            configurator.testPrefixes
        }
        val nonRestorableActual = nonRestoredSymbols.ifNotEmpty { joinToString(separator = "\n\n").trimEnd() }
        assertEqualsToTestOutputFile(actual = nonRestorableActual, extension = "nonRestorable.txt", variantChain = variantChain)
    }

    context(_: KaSession)
    protected abstract fun renderSymbolForComparison(symbol: KaSymbol, directives: RegisteredDirectives): String
}

private data class PointerWithRenderedSymbol(
    val pointer: KaSymbolPointer<*>?,
    val rendered: String,
    val shouldBeRendered: Boolean = true,
    val psiOnly: Boolean,
)

data class SymbolsData(val symbols: List<KaSymbol>, val symbolsForPrettyRendering: List<KaSymbol> = symbols)

context(session: KaSession)
private fun <S : KaSymbol> restoreSymbol(pointer: KaSymbolPointer<S>, disablePsiBasedLogic: Boolean): S? {
    val symbol = pointer.restoreSymbol(session) ?: return null
    if (disablePsiBasedLogic) symbol.dropBackingPsi()
    return symbol
}

private inline fun <T, C : Collection<T>, O> C.ifNotEmpty(body: C.() -> O?): O? = if (isNotEmpty()) body() else null

abstract class AbstractAnalysisApiBasedTest {
    protected abstract val configurator: AnalysisApiTestConfigurator
    protected abstract fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices)
    protected abstract fun <R> analyzeForTest(contextElement: KtElement, action: context(KaSession) () -> R): R
    abstract fun assertEqualsToTestOutputFile(actual: String?, extension: String, variantChain: TestVariantChain)
}

interface AnalysisApiTestConfigurator {
    val analysisApiMode: AnalysisApiMode
    val testPrefixes: TestVariantChain
}

enum class AnalysisApiMode { Ide, Standalone }
interface TestVariantChain { fun withAdditionalVariant(variant: String): TestVariantChain }
interface KtElement
interface KtFile : KtElement
interface KtTestModule { val testModule: TestModule }
interface TestModule { val directives: RegisteredDirectives }
interface RegisteredDirectives
interface TestServices { val assertions: Assertions }
interface Assertions { fun assertTrue(value: Boolean, message: () -> String) }
interface KaSession

interface KaSymbol {
    fun createPointer(): KaSymbolPointer<KaSymbol>
    val supportsOnlyPsiBasedPointersByDesign: Boolean
    fun dropBackingPsi()
}

abstract class KaSymbolPointer<out S : KaSymbol> {
    abstract fun restoreSymbol(analysisSession: KaSession): S?
    open fun pointsToTheSameSymbolAs(other: KaSymbolPointer<KaSymbol>): Boolean = this === other
}

abstract class KaFirPsiSymbolPointer<S : KaSymbol> : KaSymbolPointer<S>() {
    companion object {
        private val disablePsiPointerFlag: ThreadLocal<Boolean> = ThreadLocal.withInitial { false }

        fun <T> withDisabledPsiBasedPointers(disable: Boolean, action: () -> T): T = try {
            disablePsiPointerFlag.set(disable)
            action()
        } finally {
            disablePsiPointerFlag.remove()
        }
    }
}
