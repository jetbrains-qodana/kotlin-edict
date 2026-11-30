import com.intellij.openapi.vfs.VirtualFile

/** Used by K1's Java class reader to locate binary classes. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
