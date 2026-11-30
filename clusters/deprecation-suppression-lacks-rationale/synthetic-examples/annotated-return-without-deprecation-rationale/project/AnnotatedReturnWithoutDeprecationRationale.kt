import java.nio.file.Path

private class JvmCompilationBuilderWrapper {
    fun snapshotBasedIcConfigurationBuilder(workingDirectory: Path): Path {
        @Suppress("DEPRECATION_ERROR")
        return snapshotBasedIcConfigurationBuilder(
            workingDirectory,
            workingDirectory.resolve("shrunk-classpath-snapshot.bin"),
        )
    }

    @Deprecated("The shrunkClasspathSnapshot parameter is no longer required", level = DeprecationLevel.ERROR)
    fun snapshotBasedIcConfigurationBuilder(workingDirectory: Path, shrunkClasspathSnapshot: Path): Path =
        workingDirectory.resolve(shrunkClasspathSnapshot)
}
