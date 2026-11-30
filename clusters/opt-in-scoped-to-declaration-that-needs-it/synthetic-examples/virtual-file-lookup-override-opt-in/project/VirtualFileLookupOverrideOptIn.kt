package edict.examples.virtualfilelookup

import com.intellij.openapi.vfs.VirtualFile
import org.jetbrains.kotlin.cli.jvm.index.ClassFileFilter
import org.jetbrains.kotlin.cli.jvm.index.JavaFileExtension
import org.jetbrains.kotlin.cli.jvm.index.JavaFileExtensions
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.BinaryClassFileHandle
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.VirtualFileBasedApi
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.util.PerformanceManager

class CliVirtualFileFinder private constructor(
    private val index: JvmDependenciesIndex,
    private val filter: ClassFileFilter,
    private val enableSearchInCtSym: Boolean,
    private val kotlinClassesFromHandles: Boolean,
    private val perfManager: PerformanceManager?,
) : VirtualFileFinder(perfManager) {
    @OptIn(VirtualFileBasedApi::class)
    override fun findSourceOrBinaryVirtualFile(classId: ClassId): VirtualFile? =
        findSourceOrBinaryClass(classId)?.virtualFile

    private fun findBinaryOrSigClass(classId: ClassId): BinaryClassFileHandle? {
        val extensions = if (enableSearchInCtSym) BINARY_CLASS_AND_SIG_EXTENSIONS else BINARY_CLASS_EXTENSIONS
        return findClass(classId, extensions)
    }

    private fun findSourceOrBinaryClass(classId: ClassId): BinaryClassFileHandle? =
        findBinaryOrSigClass(classId) ?: findClass(classId, JAVA_SOURCE_EXTENSIONS)

    private fun findClass(classId: ClassId, extensions: JavaFileExtensions): BinaryClassFileHandle? =
        index.findClassFiles(classId, extensions, filter).firstOrNull()
}

private val BINARY_CLASS_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS)
private val BINARY_CLASS_AND_SIG_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS, JavaFileExtension.SIG)
private val JAVA_SOURCE_EXTENSIONS = JavaFileExtensions(JavaFileExtension.JAVA)

interface KotlinClassFinder

abstract class VirtualFileFinder(private val perfManager: PerformanceManager? = null) : KotlinClassFinder {
    abstract fun findSourceOrBinaryVirtualFile(classId: ClassId): VirtualFile?
}

interface JvmDependenciesIndex {
    fun findClassFiles(
        classId: ClassId,
        acceptedExtensions: JavaFileExtensions,
        filter: ClassFileFilter,
    ): Collection<BinaryClassFileHandle>
}

interface VirtualFileBackedClassFileHandle : BinaryClassFileHandle {
    @VirtualFileBasedApi
    val virtualFile: VirtualFile
}

@VirtualFileBasedApi
val BinaryClassFileHandle.virtualFile: VirtualFile
    get() = (this as VirtualFileBackedClassFileHandle).virtualFile
