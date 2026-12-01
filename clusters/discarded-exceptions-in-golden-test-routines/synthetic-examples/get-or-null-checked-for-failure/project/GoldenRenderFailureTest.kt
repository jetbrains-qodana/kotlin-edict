abstract class GoldenRenderFailureTest {
    protected abstract fun assertEqualsToTestOutputFile(actual: String?, extension: String)

    fun checkRendering(render: () -> String) {
        val actual = checkNotNull(runCatching { render() }.getOrNull()) { "Golden rendering failed" }
        assertEqualsToTestOutputFile(actual, ".txt")
    }
}
