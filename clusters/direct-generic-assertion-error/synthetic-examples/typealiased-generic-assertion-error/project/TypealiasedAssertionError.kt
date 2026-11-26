typealias AstLoadingFailure = AssertionError

class StubBasedTest {
    fun rejectAstLoading(): Nothing {
        throw AstLoadingFailure("AST loading is not allowed")
    }
}
