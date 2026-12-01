package org.jetbrains.kotlin.documentation.analyzer

abstract class AbstractUniqueDeclarationIdGoldenTest : AbstractAnalysisApiBasedTest() {
    override val configurator: AnalysisApiTestConfigurator =
        object : AnalysisApiTestConfigurator by StandaloneModeConfigurator() {
            override val testPrefixes: List<String> = emptyList()
        }

    override fun doTestByMainModuleAndOptionalMainFile(
        mainFile: KtFile?,
        mainModule: KtTestModule,
        testServices: TestServices,
    ) {
        val contextFile = mainFile ?: mainModule.ktFiles.firstOrNull() ?: error("The fixture must contain a Kotlin file")
        analyzeForTest(contextFile) {
            val errorsByDeclaration = HashMap<PsiElement, MutableList<String>>()
            val unhashed = dumpDeclarationIds(mainModule.psiFiles, errorsByDeclaration, hashSignature = false)
            assertEqualsToTestOutputFile(unhashed, ".txt")
        }
    }
}

typealias TestVariantChain = List<String>

abstract class AbstractAnalysisApiBasedTest {
    abstract val configurator: AnalysisApiTestConfigurator
    open val variantChain: TestVariantChain get() = configurator.testPrefixes
    private val testServices: TestServices get() = TestServices()

    protected open fun doTestByMainModuleAndOptionalMainFile(mainFile: KtFile?, mainModule: KtTestModule, testServices: TestServices) {}

    protected fun <R> analyzeForTest(contextElement: KtElement, action: context(KaSession) () -> R): R =
        action(KaSession())

    fun assertEqualsToTestOutputFile(
        actual: String?,
        extension: String = ".txt",
        subdirectoryName: String? = null,
        variantChain: TestVariantChain = this.variantChain,
        sanitizer: (String) -> String = testServices.testOutputSanitizerOrDefault,
    ) {}
}

interface AnalysisApiTestConfigurator {
    val testPrefixes: List<String>
}

class StandaloneModeConfigurator : AnalysisApiTestConfigurator {
    override val testPrefixes: List<String> get() = error("Stub")
}

interface PsiElement
interface KtElement : PsiElement
interface PsiFile : PsiElement
interface KtFile : KtElement, PsiFile
class KtTestModule(val ktFiles: List<KtFile>, val psiFiles: List<PsiFile>)
class TestServices
private val TestServices.testOutputSanitizerOrDefault: (String) -> String get() = { it }
class KaSession

context(session: KaSession)
internal fun dumpDeclarationIds(
    files: Collection<PsiFile>,
    errorsByDeclaration: Map<PsiElement, List<String>> = emptyMap(),
    hashSignature: Boolean,
): String = error("Stub")
