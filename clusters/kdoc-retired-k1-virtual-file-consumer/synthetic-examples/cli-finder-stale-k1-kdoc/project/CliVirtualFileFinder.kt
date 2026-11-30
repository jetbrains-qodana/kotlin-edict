package edict.examples.clifinder.stale

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiJavaModule
import com.intellij.psi.search.SearchScope
import org.jetbrains.kotlin.cli.jvm.index.JavaFileExtension
import org.jetbrains.kotlin.cli.jvm.index.JavaFileExtensions
import org.jetbrains.kotlin.cli.jvm.index.JavaRoot
import org.jetbrains.kotlin.cli.jvm.index.containsRoot
import org.jetbrains.kotlin.jvm.environment.JvmClasspath
import org.jetbrains.kotlin.jvm.environment.JvmClasspathRootId
import org.jetbrains.kotlin.load.java.structure.impl.classFiles.BinaryClassFileHandle
import org.jetbrains.kotlin.load.kotlin.ClassFileHandleKotlinClass
import org.jetbrains.kotlin.load.kotlin.KotlinBinaryClassCache
import org.jetbrains.kotlin.load.kotlin.KotlinClassFinder.Result
import org.jetbrains.kotlin.metadata.deserialization.MetadataVersion
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.PerformanceManager
import org.jetbrains.kotlin.utils.sure
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

private val BINARY_CLASS_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS)
private val BINARY_CLASS_AND_SIG_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS, JavaFileExtension.SIG)
private val JAVA_SOURCE_EXTENSIONS = JavaFileExtensions(JavaFileExtension.JAVA)

/**
 * Finds Kotlin binary classes in [index], applying [filter] during index traversal.
 *
 * Compiler code uses the [JvmClasspath] constructor, which reads Kotlin classes through [BinaryClassFileHandle]s
 * ([ClassFileHandleKotlinClass]). Finders over a file filter (Analysis API or K1 adapters over `GlobalSearchScope`) keep the
 * [VirtualFile]-based Kotlin classes of [VirtualFileFinder], which K1 and the decompiler still inspect.
 *
 * TODO(KT-90203): drop the file filter constructor once K1 and the Analysis API adapters are gone or read handles; the
 *  finder then becomes handle-only and should be renamed.
 */
class CliVirtualFileFinder private constructor(
    private val index: JvmDependenciesIndex,
    private val filter: ClassFileFilter,
    private val enableSearchInCtSym: Boolean,
    private val kotlinClassesFromHandles: Boolean,
    private val perfManager: PerformanceManager?,
) : VirtualFileFinder(perfManager) {
    constructor(
        index: JvmDependenciesIndex,
        accepts: (VirtualFile) -> Boolean,
        enableSearchInCtSym: Boolean,
        perfManager: PerformanceManager?,
    ) : this(index, ClassFileFilter { _, file -> accepts(file) }, enableSearchInCtSym, kotlinClassesFromHandles = false, perfManager)

    constructor(
        index: JvmDependenciesIndex,
        classpath: JvmClasspath,
        enableSearchInCtSym: Boolean,
        perfManager: PerformanceManager?,
    ) : this(index, JvmClasspathRootFilter(classpath), enableSearchInCtSym, kotlinClassesFromHandles = true, perfManager)

    override fun findVirtualFileWithHeader(classId: ClassId): VirtualFile? = findBinaryOrSigClass(classId)?.file

    override fun findSourceOrBinaryVirtualFile(classId: ClassId): VirtualFile? =
        (findBinaryOrSigClass(classId) ?: findClass(classId, JAVA_SOURCE_EXTENSIONS))?.file

    override fun findKotlinClassOrContent(classId: ClassId, metadataVersion: MetadataVersion): Result? {
        if (!kotlinClassesFromHandles) return super.findKotlinClassOrContent(classId, metadataVersion)
        val classFile = findBinaryOrSigClass(classId) ?: return null
        return readKotlinClass(classFile.asBinaryClassFileHandle(), metadataVersion)
    }

    override fun findKotlinClassOrContent(javaClass: JavaClass, metadataVersion: MetadataVersion): Result? {
        if (!kotlinClassesFromHandles || javaClass !is BinaryJavaClass) return super.findKotlinClassOrContent(javaClass, metadataVersion)
        return readKotlinClass(javaClass.classFile, metadataVersion)
    }

    private fun readKotlinClass(classFile: BinaryClassFileHandle, metadataVersion: MetadataVersion): Result? {
        if (classFile.extension != JavaFileExtension.CLASS.extension) return null
        if (classFile.nameWithoutExtension == PsiJavaModule.MODULE_INFO_CLASS) return null
        return ClassFileHandleKotlinClass.create(classFile, metadataVersion, perfManager)
    }

    private fun findBinaryOrSigClass(classId: ClassId): IndexedClassFile? {
        val extensions = if (enableSearchInCtSym) BINARY_CLASS_AND_SIG_EXTENSIONS else BINARY_CLASS_EXTENSIONS
        return findClass(classId, extensions)
    }

    private fun findClass(classId: ClassId, extensions: JavaFileExtensions): IndexedClassFile? =
        index.findClassFiles(classId, extensions, filter).firstOrNull()
}

interface KotlinClassFinder {
    fun findKotlinClassOrContent(classId: ClassId, metadataVersion: MetadataVersion): Result?
    fun findKotlinClassOrContent(javaClass: JavaClass, metadataVersion: MetadataVersion): Result?
}

abstract class VirtualFileFinder(private val perfManager: PerformanceManager? = null) : KotlinClassFinder {
    abstract fun findVirtualFileWithHeader(classId: ClassId): VirtualFile?
    abstract fun findSourceOrBinaryVirtualFile(classId: ClassId): VirtualFile?

    override fun findKotlinClassOrContent(classId: ClassId, metadataVersion: MetadataVersion): Result? {
        val file = findVirtualFileWithHeader(classId) ?: return null
        return KotlinBinaryClassCache.getKotlinBinaryClassOrClassFileContent(file, metadataVersion, perfManager = perfManager)
    }

    override fun findKotlinClassOrContent(javaClass: JavaClass, metadataVersion: MetadataVersion): Result? {
        var file = (javaClass as? VirtualFileBoundJavaClass)?.virtualFile ?: return null
        if (javaClass.outerClass != null) {
            file = file.parent!!.findChild(classFileName(javaClass) + ".class").sure { "Virtual file not found for $javaClass" }
        }
        return KotlinBinaryClassCache.getKotlinBinaryClassOrClassFileContent(file, metadataVersion, perfManager = perfManager)
    }

    private fun classFileName(jClass: JavaClass): String {
        val simpleName = jClass.name.asString()
        val outerClass = jClass.outerClass ?: return simpleName
        return classFileName(outerClass) + "$" + simpleName
    }
}

interface JavaClass {
    val fqName: FqName?
    val name: Name
    val outerClass: JavaClass?
}

interface VirtualFileBoundJavaClass : JavaClass {
    val virtualFile: VirtualFile?
    fun isFromSourceCodeInScope(scope: SearchScope): Boolean
}

class BinaryJavaClass(val classFile: BinaryClassFileHandle, override val fqName: FqName, override val outerClass: JavaClass?) :
    VirtualFileBoundJavaClass {
    override val virtualFile: VirtualFile?
        get() = (classFile as? VirtualFileBackedClassFileHandle)?.virtualFile

    override val name: Name get() = fqName.shortName()
    override fun isFromSourceCodeInScope(scope: SearchScope): Boolean = false
}

interface VirtualFileBackedClassFileHandle : BinaryClassFileHandle {
    val virtualFile: VirtualFile
}

class VfsClassFileHandle(override val virtualFile: VirtualFile, val root: JavaRoot) : VirtualFileBackedClassFileHandle {
    private val modificationStamp: Long = virtualFile.modificationStamp

    override val nameWithoutExtension: String get() = virtualFile.nameWithoutExtension
    override val extension: String get() = virtualFile.extension.orEmpty()
    override val rootId: JvmClasspathRootId get() = root.id
    override val rootPath: Path? get() = root.libraryPath()
    override val pathForDiagnostics: String get() = virtualFile.path

    override fun readBytes(): ByteArray = virtualFile.contentsToByteArray()

    override fun sibling(nameWithExtension: String): BinaryClassFileHandle? =
        virtualFile.parent?.findChild(nameWithExtension)?.let { VfsClassFileHandle(it, root) }

    override fun equals(other: Any?): Boolean = this === other ||
        other is VfsClassFileHandle && virtualFile == other.virtualFile && modificationStamp == other.modificationStamp

    override fun hashCode(): Int = virtualFile.hashCode()
    override fun toString(): String = virtualFile.toString()
}

fun interface ClassFileFilter {
    fun accepts(root: VirtualFile, file: VirtualFile): Boolean
}

class JvmClasspathRootFilter(private val classpath: JvmClasspath) : ClassFileFilter {
    private val acceptedRoots = ConcurrentHashMap<VirtualFile, Boolean>()

    override fun accepts(root: VirtualFile, file: VirtualFile): Boolean =
        acceptedRoots.computeIfAbsent(root, classpath::containsRoot)
}

class IndexedClassFile(val file: VirtualFile, val root: JavaRoot)

private fun IndexedClassFile.asBinaryClassFileHandle(): BinaryClassFileHandle = VfsClassFileHandle(file, root)

interface JvmDependenciesIndex {
    fun findClassFiles(classId: ClassId, acceptedExtensions: JavaFileExtensions): Collection<IndexedClassFile>

    fun findClassFiles(classId: ClassId, acceptedExtensions: JavaFileExtensions, filter: ClassFileFilter): Collection<IndexedClassFile> =
        findClassFiles(classId, acceptedExtensions).filter { filter.accepts(it.root.file, it.file) }
}
