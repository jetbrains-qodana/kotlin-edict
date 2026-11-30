import com.intellij.openapi.vfs.VirtualFile

/** Remove this lookup (previously called the binary class finder) once K1 switches to the new reader. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
