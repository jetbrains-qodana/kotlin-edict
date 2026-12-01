abstract class AbstractSymbolTest : AbstractAnalysisApiBasedTest() {
    private fun doTestByMainFile(
        mainFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
        disablePsiBasedLogic: Boolean,
    ) {
        fun safePointer(ktSymbol: KaSymbol): Result<KaSymbolPointer<*>> = ktSymbol.runCatching {
            createPointerForTest(disablePsiBasedLogic = disablePsiBasedLogic)
        }.onSuccess {
            assertSymbolPointer(it, testServices)
        }

        val directives = mainModule.testModule.directives
        val pointersWithRendered = analyzeForTest(mainFile) {
            val symbols = collectSymbols(mainFile, testServices).symbols
            if (disablePsiBasedLogic) symbols.forEach(KaSymbol::dropBackingPsi)
            symbols.map { symbol ->
                PointerWithRenderedSymbol(
                    pointerResult = safePointer(symbol),
                    rendered = renderSymbolForComparison(symbol, directives),
                    psiOnly = symbol.supportsOnlyPsiBasedPointersByDesign,
                )
            }
        }
        configurator.doGlobalModuleStateModification(mainFile.project)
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
            pointersWithRendered.forEach { (pointerResult, expectedRender, _, psiOnly) ->
                fun addNonRestoredSymbol(exceptionRender: String? = null) {
                    if (!psiOnly || !disablePsiBasedLogic) {
                        nonRestoredSymbols += listOfNotNull(exceptionRender, expectedRender).joinToString(separator = "\n")
                    }
                }

                val pointer = pointerResult.getOrNull()
                val restoredResult = pointer?.let { runCatching { restoreSymbol(it, disablePsiBasedLogic) } }
                val restored = restoredResult?.getOrNull()
                if (restored == null) {
                    val creationException = pointerResult.exceptionOrNull()
                    val restorationException = restoredResult?.exceptionOrNull()
                    addNonRestoredSymbol(
                        exceptionRender = when {
                            creationException != null -> creationException.renderPointerException(EXCEPTION_ON_CREATION)
                            restorationException != null -> restorationException.renderPointerException(EXCEPTION_ON_RESTORATION)
                            else -> null
                        }
                    )
                }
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
    val pointerResult: Result<KaSymbolPointer<*>>,
    val rendered: String,
    val shouldBeRendered: Boolean = true,
    val psiOnly: Boolean,
)

data class SymbolsData(val symbols: List<KaSymbol>, val symbolsForPrettyRendering: List<KaSymbol> = symbols)

private const val EXCEPTION_ON_CREATION = "EXCEPTION_ON_CREATION"
private const val EXCEPTION_ON_RESTORATION = "EXCEPTION_ON_RESTORATION"
private val IDENTITY_HASH_CODE_REGEX = Regex("""(?<=[\w$])@\p{XDigit}+\b""")

private fun Throwable.renderPointerException(kind: String): String {
    val stableMessage = message?.replace(IDENTITY_HASH_CODE_REGEX, "@HASH")
    return "$kind: ${this::class.java.name}: $stableMessage"
}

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
    fun doGlobalModuleStateModification(project: Project)
}

enum class AnalysisApiMode { Ide, Standalone }
interface TestVariantChain { fun withAdditionalVariant(variant: String): TestVariantChain }
interface Project
interface KtElement
interface KtFile : KtElement { val project: Project }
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
