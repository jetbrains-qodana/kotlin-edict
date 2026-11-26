class PlaywrightTestExecutor {
    var currentRunnerName: String = ""

    fun execute(runner: Runner) {
        // Gradle's test reporting API, which only supports one test report per root and overwrites previously created reports.
        // This will get easier once we split each runner into its own Gradle task (see KT-86706).
        // TODO: It would be better to eventually make currentRunnerName the ID of the Root node when we have
        // one root per runner - see comment above.
        currentRunnerName = runner.name
    }
}

data class Runner(val name: String)
