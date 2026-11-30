package org.jetbrains.kotlin.cli.jvm.compiler

import com.intellij.openapi.vfs.VirtualFile
import org.jetbrains.kotlin.jvm.environment.JvmClasspath
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.BinaryClassFileHandle
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.VirtualFileBackedClassFileHandle
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.VirtualFileBasedApi
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.util.PerformanceManager

private val BINARY_CLASS_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS)
private val BINARY_CLASS_AND_SIG_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS, JavaFileExtension.SIG)

class CliVirtualFileFinder private constructor(
    private val index: JvmDependenciesIndex,
    private val filter: ClassFileFilter,
    private val enableSearchInCtSym: Boolean,
    private val kotlinClassesFromHandles: Boolean,
    private val perfManager: PerformanceManager?,
) : VirtualFileFinder(perfManager) {
    @OptIn(VirtualFileBasedApi::class)
    override fun findVirtualFileWithHeader(classId: ClassId): VirtualFile? =
        findBinaryOrSigClass(classId)?.virtualFile

    @VirtualFileBasedApi
    constructor(
        index: JvmDependenciesIndex,
        accepts: (VirtualFile) -> Boolean,
        enableSearchInCtSym: Boolean,
        perfManager: PerformanceManager?,
    ) : this(index, ClassFileFilter { accepts(it.virtualFile) }, enableSearchInCtSym, kotlinClassesFromHandles = false, perfManager)

    constructor(
        index: JvmDependenciesIndex,
        classpath: JvmClasspath,
        enableSearchInCtSym: Boolean,
        perfManager: PerformanceManager?,
    ) : this(index, JvmClasspathRootFilter(classpath), enableSearchInCtSym, kotlinClassesFromHandles = true, perfManager)

    private fun findBinaryOrSigClass(classId: ClassId): BinaryClassFileHandle? {
        val extensions = if (enableSearchInCtSym) BINARY_CLASS_AND_SIG_EXTENSIONS else BINARY_CLASS_EXTENSIONS
        return findClass(classId, extensions)
    }

    private fun findClass(classId: ClassId, extensions: JavaFileExtensions): BinaryClassFileHandle? =
        index.findClassFiles(classId, extensions, filter).firstOrNull()
}

interface KotlinClassFinder

abstract class VirtualFileFinder(private val perfManager: PerformanceManager? = null) : KotlinClassFinder {
    abstract fun findVirtualFileWithHeader(classId: ClassId): VirtualFile?
}

@VirtualFileBasedApi
val BinaryClassFileHandle.virtualFile: VirtualFile
    get() = (this as VirtualFileBackedClassFileHandle).virtualFile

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

class JvmClasspathRootFilter(classpath: JvmClasspath) : ClassFileFilter {
    override fun accepts(file: BinaryClassFileHandle): Boolean = error("Classpath filter stub")
}

enum class JavaFileExtension { CLASS, SIG }

class JavaFileExtensions(val extensions: Collection<JavaFileExtension>) {
    constructor(vararg extensions: JavaFileExtension) : this(extensions.asList())
}
