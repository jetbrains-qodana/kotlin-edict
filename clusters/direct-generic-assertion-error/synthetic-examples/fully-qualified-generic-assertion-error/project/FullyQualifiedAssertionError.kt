class StubBasedTest {
    fun rejectAstLoading(): Nothing {
        throw kotlin.AssertionError("AST loading is not allowed")
    }
}
