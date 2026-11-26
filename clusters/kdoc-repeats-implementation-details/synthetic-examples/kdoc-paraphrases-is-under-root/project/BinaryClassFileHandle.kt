data class JvmClasspathRootId(val id: String)

interface BinaryClassFileHandle {
    /**
     * Whether this class file lies in [classpathRoot].
     */
    fun isUnder(classpathRoot: JvmClasspathRootId): Boolean
}
