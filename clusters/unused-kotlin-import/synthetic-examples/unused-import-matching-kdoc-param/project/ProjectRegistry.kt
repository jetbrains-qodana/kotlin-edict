import kotlin.io.path.name

interface ProjectRegistry {
    /**
     * Registers a project.
     *
     * @param name the project name
     */
    fun register(name: String)
}
