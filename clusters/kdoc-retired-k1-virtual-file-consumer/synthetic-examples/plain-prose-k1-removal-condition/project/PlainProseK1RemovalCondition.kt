import com.intellij.openapi.vfs.VirtualFile

/** Remove this lookup once K1 stops reading class files from the VFS. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
