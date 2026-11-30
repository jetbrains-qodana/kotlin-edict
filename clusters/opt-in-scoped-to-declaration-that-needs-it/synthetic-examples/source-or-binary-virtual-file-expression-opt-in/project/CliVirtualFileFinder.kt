package org.jetbrains.kotlin.cli.jvm.compiler

import com.intellij.openapi.vfs.VirtualFile
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.BinaryClassFileHandle
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.VirtualFileBackedClassFileHandle
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.VirtualFileBasedApi
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.util.PerformanceManager

class CliVirtualFileFinder @VirtualFileBasedApi constructor(
    index: JvmDependenciesIndex,
    accepts: (VirtualFile) -> Boolean,
    enableSearchInCtSym: Boolean,
    perfManager: PerformanceManager?,
) : VirtualFileFinder(perfManager) {
    @OptIn(VirtualFileBasedApi::class)
    private val classFiles =
        JvmIndexKotlinClassFinder(index, { accepts(it.virtualFile) }, enableSearchInCtSym, perfManager)

    override fun findSourceOrBinaryVirtualFile(classId: ClassId): VirtualFile? =
        @OptIn(VirtualFileBasedApi::class) classFiles.findSourceOrBinaryClassFile(classId)?.virtualFile
}

interface KotlinClassFinder

abstract class VirtualFileFinder(private val perfManager: PerformanceManager? = null) : KotlinClassFinder {
    abstract fun findSourceOrBinaryVirtualFile(classId: ClassId): VirtualFile?
}

@VirtualFileBasedApi
val BinaryClassFileHandle.virtualFile: VirtualFile
    get() = (this as VirtualFileBackedClassFileHandle).virtualFile

private val BINARY_CLASS_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS)
private val BINARY_CLASS_AND_SIG_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS, JavaFileExtension.SIG)
private val JAVA_SOURCE_EXTENSIONS = JavaFileExtensions(JavaFileExtension.JAVA)

class JvmIndexKotlinClassFinder internal constructor(
    private val index: JvmDependenciesIndex,
    private val filter: ClassFileFilter,
    private val enableSearchInCtSym: Boolean,
    private val perfManager: PerformanceManager?,
) : KotlinClassFinder {
    fun findBinaryClassFile(classId: ClassId): BinaryClassFileHandle? {
        val extensions = if (enableSearchInCtSym) BINARY_CLASS_AND_SIG_EXTENSIONS else BINARY_CLASS_EXTENSIONS
        return findClass(classId, extensions)
    }

    fun findSourceOrBinaryClassFile(classId: ClassId): BinaryClassFileHandle? =
        findBinaryClassFile(classId) ?: findClass(classId, JAVA_SOURCE_EXTENSIONS)

    private fun findClass(classId: ClassId, extensions: JavaFileExtensions): BinaryClassFileHandle? =
        index.findClassFiles(classId, extensions, filter).firstOrNull()
}

interface JvmDependenciesIndex {
    fun findClassFiles(classId: ClassId, acceptedExtensions: JavaFileExtensions): Collection<BinaryClassFileHandle>

    fun findClassFiles(
        classId: ClassId,
        acceptedExtensions: JavaFileExtensions,
        filter: ClassFileFilter,
    ): Collection<BinaryClassFileHandle> = findClassFiles(classId, acceptedExtensions).filter(filter::accepts)
}

fun interface ClassFileFilter {
    fun accepts(file: BinaryClassFileHandle): Boolean
}

enum class JavaFileExtension { JAVA, CLASS, SIG }

class JavaFileExtensions(val extensions: Collection<JavaFileExtension>) {
    constructor(vararg extensions: JavaFileExtension) : this(extensions.asList())
}
