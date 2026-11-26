class PlaywrightTestExecutor {
    fun execute(runners: List<String>) {
        // TODO(KT-86706): Ideally, create a separate root for each runner once each runner has its own Gradle task.
        root {
            for (runner in runners) suite(runner)
        }
    }

    private fun root(body: () -> Unit) = body()
    private fun suite(name: String) = name.length
}
