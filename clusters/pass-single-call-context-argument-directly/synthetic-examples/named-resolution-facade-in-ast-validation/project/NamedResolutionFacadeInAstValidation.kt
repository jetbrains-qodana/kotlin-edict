package examples.contextarguments

class Project
interface KtElement { val project: Project }
open class KtFile(override val project: Project) : KtElement {
    val stub: PsiFileStub<KtFile>? get() = TODO()
    fun calcTreeElement(): TreeElement = TODO()
}
interface PsiFileStub<out File : KtFile>
class TreeElement
interface KaModule
class KtTestModule
class LLResolutionFacade
class StringDirective
abstract class RegisteredDirectives { abstract operator fun contains(directive: StringDirective): Boolean }
abstract class TestModuleStructure { abstract val allDirectives: RegisteredDirectives }
abstract class Assertions { abstract fun assertTrue(value: Boolean, message: (() -> String)? = null) }
class TestServices
private val TestServices.moduleStructure: TestModuleStructure get() = TODO()
private val TestServices.assertions: Assertions get() = TODO()

private inline fun <Result> withResolutionFacade(context: KtElement, action: (LLResolutionFacade) -> Result): Result =
    withResolutionFacade(resolveModule(context), action)
private inline fun <Result> withResolutionFacade(module: KaModule, action: (LLResolutionFacade) -> Result): Result =
    action(resolveFacade(module))
private fun resolveModule(context: KtElement): KaModule = TODO()
private fun resolveFacade(module: KaModule): LLResolutionFacade = TODO()
private fun clearCaches(project: Project): Unit = TODO()
private fun installAstLoadingAssertion(file: KtFile): AutoCloseable = TODO()

abstract class AbstractAnalysisApiBasedTest {
    protected open fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices): Unit = TODO()

    protected fun <Result> withAstLoadingAssertion(file: KtFile, action: () -> Result): Result {
        val assertion = installAstLoadingAssertion(file)
        return try {
            action()
        } finally {
            assertion.close()
        }
    }
}

abstract class AbstractLLStubBasedTest<StubBasedOutput> : AbstractAnalysisApiBasedTest() {
    protected object Directives { val IGNORE_TREE_ACCESS = StringDirective() }

    override fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices) {
        if (Directives.IGNORE_TREE_ACCESS in testServices.moduleStructure.allDirectives) return

        val output = withAstLoadingAssertion(mainFile) {
            withResolutionFacade(mainFile) { facade ->
                collectStubBasedOutput(mainFile, mainModule, testServices, facade)
            }
        }

        clearCaches(mainFile.project)
        mainFile.calcTreeElement()
        testServices.assertions.assertTrue(mainFile.stub == null) { "Stub shouldn't be present for loaded file" }

        withResolutionFacade(mainFile) { facade ->
            doAstBasedValidation(output, mainFile, mainModule, testServices, facade = facade)
        }
    }

    private fun collectStubBasedOutput(
        stubBasedFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
        facade: LLResolutionFacade,
    ): StubBasedOutput = TODO()

    context(facade: LLResolutionFacade)
    abstract fun doAstBasedValidation(
        stubBasedOutput: StubBasedOutput,
        astBasedFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
    )
}
