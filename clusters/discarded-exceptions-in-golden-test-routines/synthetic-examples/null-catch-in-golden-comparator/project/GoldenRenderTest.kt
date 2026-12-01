abstract class GoldenRenderTest {
    protected abstract fun assertEqualsToTestOutputFile(actual: String?, extension: String)

    fun checkRendering(render: () -> String) {
        val actual = try {
            render()
        } catch (_: IllegalArgumentException) {
            null
        }
        assertEqualsToTestOutputFile(actual, ".txt")
    }
}
