class PlaywrightTestExecutor {
    var currentRunnerName: String = ""

    fun execute(runner: Runner) {
        // TODO(KT-86706): It would be better to eventually make currentRunnerName the ID of the Root node.
        currentRunnerName = runner.name
    }
}

data class Runner(val name: String)
