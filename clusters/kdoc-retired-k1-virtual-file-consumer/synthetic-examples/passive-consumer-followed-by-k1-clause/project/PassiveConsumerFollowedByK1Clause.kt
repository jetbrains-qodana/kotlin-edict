import com.intellij.openapi.vfs.VirtualFile

/** This lookup is used by the decompiler, and K1 has already migrated to the new reader. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
