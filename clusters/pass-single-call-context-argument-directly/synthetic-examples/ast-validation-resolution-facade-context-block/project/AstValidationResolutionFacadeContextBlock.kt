package edict.examples.astvalidation

abstract class AbstractLLStubBasedTest<StubBasedOutput> : AbstractAnalysisApiBasedTest() {
    protected object Directives {
        val IGNORE_TREE_ACCESS: StringDirective = TODO()
    }

    override fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices) {
        if (Directives.IGNORE_TREE_ACCESS in testServices.moduleStructure.allDirectives) return

        val output = withAstLoadingAssertion(mainFile) {
            withResolutionFacade(mainFile) { facade ->
                doStubBasedTest(mainFile, mainModule, testServices, facade = facade)
            }
        }

        clearCaches(mainFile.project)
        mainFile.calcTreeElement()
        testServices.assertions.assertTrue(mainFile.stub == null) { "Stub shouldn't be present for loaded file" }

        withResolutionFacade(mainFile) { facade ->
            context(facade) {
                doAstBasedValidation(output, mainFile, mainModule, testServices)
            }
        }
    }

    context(facade: LLResolutionFacade)
    abstract fun doStubBasedTest(
        stubBasedFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
    ): StubBasedOutput

    context(facade: LLResolutionFacade)
    abstract fun doAstBasedValidation(
        stubBasedOutput: StubBasedOutput,
        astBasedFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
    )
}

abstract class AbstractAnalysisApiBasedTest {
    protected open fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices): Unit = TODO()
    protected fun <T> withAstLoadingAssertion(file: KtFile, action: () -> T): T = TODO()
}

interface KtElement {
    val project: Project
}

interface KtFile : KtElement {
    val stub: KotlinFileStub?
    fun calcTreeElement(): FileElement
}

interface Project
interface KotlinFileStub
interface FileElement
interface KtTestModule
interface LLResolutionFacade
interface StringDirective

interface TestServices {
    val moduleStructure: TestModuleStructure
    val assertions: Assertions
}

interface TestModuleStructure {
    val allDirectives: RegisteredDirectives
}

interface RegisteredDirectives {
    operator fun contains(directive: StringDirective): Boolean
}

interface Assertions {
    fun assertTrue(value: Boolean, message: () -> String)
}

inline fun <R> withResolutionFacade(context: KtElement, action: (LLResolutionFacade) -> R): R = TODO()

internal fun clearCaches(project: Project): Unit = TODO()
