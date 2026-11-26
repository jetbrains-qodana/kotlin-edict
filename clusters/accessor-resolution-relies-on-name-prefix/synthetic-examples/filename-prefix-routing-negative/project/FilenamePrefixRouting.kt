private class SourceRoots(val tests: String, val production: String)

private fun sourceRoot(fileName: String, roots: SourceRoots): String {
    val isTestFile = fileName.startsWith("test")
    return if (isTestFile) roots.tests else roots.production
}