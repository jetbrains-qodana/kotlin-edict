class VirtualFile(val presentableUrl: String)

class StubBasedTest {
    fun rejectAstLoading(file: VirtualFile, accessedFile: VirtualFile) {
        if (accessedFile === file) {
            throw AstLoadingAssertionError(accessedFile)
        }
    }

    protected class AstLoadingAssertionError(file: VirtualFile) : AssertionError(
        "AST loading is not allowed for '${file.presentableUrl}' in the stub-based part of the test"
    )
}
