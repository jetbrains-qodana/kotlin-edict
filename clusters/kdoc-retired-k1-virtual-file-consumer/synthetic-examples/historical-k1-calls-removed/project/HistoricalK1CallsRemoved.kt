import com.intellij.openapi.vfs.VirtualFile

/** K1 calls to this lookup were removed during the frontend migration. */
fun findClassFile(index: Map<String, VirtualFile>, name: String): VirtualFile? = index[name]
