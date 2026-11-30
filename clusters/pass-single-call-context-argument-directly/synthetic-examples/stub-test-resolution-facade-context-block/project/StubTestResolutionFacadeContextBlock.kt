package example.stubtest

interface KtElement
open class KtFile : KtElement
class KtTestModule
class TestServices
interface KaModule
class LLResolutionFacade internal constructor()

sealed class Directive
class StringDirective : Directive()
abstract class SimpleDirectivesContainer

abstract class RegisteredDirectives : Iterable<Directive> {
    abstract operator fun contains(directive: Directive): Boolean
}

abstract class TestModuleStructure {
    abstract val allDirectives: RegisteredDirectives
}

val TestServices.moduleStructure: TestModuleStructure get() = TODO()

fun getModule(context: KtElement): KaModule = TODO()
fun getResolutionFacade(module: KaModule): LLResolutionFacade = TODO()

inline fun <R> withResolutionFacade(context: KtElement, action: (LLResolutionFacade) -> R): R =
    withResolutionFacade(getModule(context), action)

inline fun <R> withResolutionFacade(module: KaModule, action: (LLResolutionFacade) -> R): R =
    action(getResolutionFacade(module))

abstract class AbstractAnalysisApiBasedTest {
    protected open fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices): Unit = TODO()

    protected fun <T> withAstLoadingAssertion(file: KtFile, action: () -> T): T = action()
}

abstract class AbstractLLStubBasedTest<StubBasedOutput> : AbstractAnalysisApiBasedTest() {
    protected object Directives : SimpleDirectivesContainer() {
        val IGNORE_TREE_ACCESS: StringDirective get() = TODO()
    }

    override fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices) {
        if (Directives.IGNORE_TREE_ACCESS in testServices.moduleStructure.allDirectives) return

        @Suppress("UNUSED_VARIABLE")
        val output = withAstLoadingAssertion(mainFile) {
            withResolutionFacade(mainFile) { facade ->
                context(facade) {
                    doStubBasedTest(mainFile, mainModule, testServices)
                }
            }
        }
    }

    context(facade: LLResolutionFacade)
    abstract fun doStubBasedTest(
        stubBasedFile: KtFile,
        mainModule: KtTestModule,
        testServices: TestServices,
    ): StubBasedOutput
}
