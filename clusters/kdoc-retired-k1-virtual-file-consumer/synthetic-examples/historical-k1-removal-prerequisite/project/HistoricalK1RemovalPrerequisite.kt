import com.intellij.openapi.vfs.VirtualFile

/** Historically, this lookup could be removed only after K1 switched to the new class-file reader. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
