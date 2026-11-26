class VirtualFile(val presentableUrl: String)

class StubBasedTest {
    fun rejectAstLoading(file: VirtualFile, accessedFile: VirtualFile) {
        if (accessedFile === file) {
            throw AssertionError(
                "Access to tree elements not allowed for '${accessedFile.presentableUrl}'. " +
                    "Try using stub-based PSI API to avoid expensive AST loading."
            )
        }
    }
}
