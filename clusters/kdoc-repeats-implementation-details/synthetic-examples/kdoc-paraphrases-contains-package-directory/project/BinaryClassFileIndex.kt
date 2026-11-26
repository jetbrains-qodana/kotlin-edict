data class FqName(val value: String)

interface BinaryClassFileIndex {
    /** Whether any binary root contains the directory of [packageFqName]. */
    fun containsPackageDirectory(packageFqName: FqName): Boolean
}
