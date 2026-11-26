private const val COMPONENT_DIRECTORY_NAME = "component"

private class ExecutableWasmWasi(private val outputDirBase: String) {
    val componentOutputDirectory: String =
        "$outputDirBase/$COMPONENT_DIRECTORY_NAME"
}