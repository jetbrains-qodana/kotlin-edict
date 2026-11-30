import com.intellij.openapi.vfs.VirtualFile

/** TODO(KT-12345): Keep this lookup until K1 switches to the new class-file reader. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
