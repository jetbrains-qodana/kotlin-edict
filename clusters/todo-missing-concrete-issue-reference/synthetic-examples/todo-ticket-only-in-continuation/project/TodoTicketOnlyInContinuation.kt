class PlaywrightTestExecutor {
    fun execute() {
        // TODO: Ideally, we'd like to create a separate root for each runner, but this doesn't currently play well with
        // Gradle's test reporting API, which only supports one test report per root and overwrites previously created reports.
        // This will get easier once we split each runner into its own Gradle task (see KT-86706).
        root()
    }

    private fun root() {}
}
