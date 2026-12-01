import java.nio.file.Path

/**
 * @return The path to the config directory.
 */
fun pathToConfigDirectory(root: Path): Path = root.resolve("config")
