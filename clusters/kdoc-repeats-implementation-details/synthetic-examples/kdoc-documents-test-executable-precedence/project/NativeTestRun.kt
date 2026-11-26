class TestExecutable(val path: String)
sealed interface ExecutionSource
class ExecutableSource(val executable: TestExecutable) : ExecutionSource

class NativeBinaryTestRun {
    private var executionSource: ExecutionSource? = null

    /**
     * Sets this test run to use the specified [testExecutable].
     *
     * This overrides other [executionSource] options.
     */
    fun setExecutionSourceFrom(testExecutable: TestExecutable) {
        executionSource = ExecutableSource(testExecutable)
    }
}
