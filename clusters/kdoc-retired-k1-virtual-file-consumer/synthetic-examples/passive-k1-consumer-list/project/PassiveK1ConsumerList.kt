import com.intellij.openapi.vfs.VirtualFile

/** Used by the Analysis API and K1 to find binary class files. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
