package edict.examples.virtualfileheader

@RequiresOptIn(
    message = "Reads classes through IntelliJ Platform VirtualFiles; prefer BinaryClassFileHandle",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.CONSTRUCTOR)
annotation class VirtualFileBasedApi

abstract class VirtualFile
class ClassId
class PerformanceManager
interface JvmDependenciesIndex
interface BinaryClassFileHandle

interface VirtualFileBackedClassFileHandle : BinaryClassFileHandle {
    @VirtualFileBasedApi
    val virtualFile: VirtualFile
}

@VirtualFileBasedApi
val BinaryClassFileHandle.virtualFile: VirtualFile
    get() = (this as VirtualFileBackedClassFileHandle).virtualFile

fun interface ClassFileFilter {
    fun accepts(file: BinaryClassFileHandle): Boolean
}

class JvmIndexKotlinClassFinder internal constructor(
    private val index: JvmDependenciesIndex,
    private val filter: ClassFileFilter,
    private val enableSearchInCtSym: Boolean,
    private val perfManager: PerformanceManager?,
) {
    fun findBinaryClassFile(classId: ClassId): BinaryClassFileHandle? = TODO()
}

abstract class VirtualFileFinder(private val perfManager: PerformanceManager? = null) {
    abstract fun findVirtualFileWithHeader(classId: ClassId): VirtualFile?
}

class CliVirtualFileFinder @VirtualFileBasedApi constructor(
    index: JvmDependenciesIndex,
    accepts: (VirtualFile) -> Boolean,
    enableSearchInCtSym: Boolean,
    perfManager: PerformanceManager?,
) : VirtualFileFinder(perfManager) {
    @OptIn(VirtualFileBasedApi::class)
    private val classFiles =
        JvmIndexKotlinClassFinder(index, { accepts(it.virtualFile) }, enableSearchInCtSym, perfManager)

    override fun findVirtualFileWithHeader(classId: ClassId): VirtualFile? =
        @OptIn(VirtualFileBasedApi::class) classFiles.findBinaryClassFile(classId)?.virtualFile
}
