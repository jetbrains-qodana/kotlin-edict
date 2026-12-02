import com.intellij.openapi.vfs.VirtualFile

/** K1 uses this lookup for binary classes, not for source files. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
