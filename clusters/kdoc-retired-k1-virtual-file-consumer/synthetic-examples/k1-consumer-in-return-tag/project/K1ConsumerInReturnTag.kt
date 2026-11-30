import com.intellij.openapi.vfs.VirtualFile

/**
 * Finds the class file in the supplied index.
 *
 * @return the virtual file used by K1 to load the binary class, or null if absent
 */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
