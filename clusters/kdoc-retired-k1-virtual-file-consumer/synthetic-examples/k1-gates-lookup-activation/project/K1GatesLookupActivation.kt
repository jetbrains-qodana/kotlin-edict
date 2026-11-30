import com.intellij.openapi.vfs.VirtualFile

/** This lookup should remain disabled until K1 switches to the new class-file reader. */
fun findClassFile(index: Map<String, VirtualFile>, name: String, enabled: Boolean = false): VirtualFile? =
    if (enabled) index[name] else null
