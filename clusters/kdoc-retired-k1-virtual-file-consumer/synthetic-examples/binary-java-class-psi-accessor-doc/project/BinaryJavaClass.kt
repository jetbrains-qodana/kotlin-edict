package org.jetbrains.kotlin.load.java.structure.impl.classFiles

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.SearchScope
import org.jetbrains.org.objectweb.asm.ClassVisitor
import org.jetbrains.org.objectweb.asm.Opcodes

class BinaryJavaClass(
    val classFile: BinaryClassFileHandle,
    override val fqName: FqName,
    internal val context: ClassifierResolutionContext,
    private val signatureParser: BinaryClassSignatureParser,
    override var access: Int = 0,
    override val outerClass: JavaClass?,
    classContent: ByteArray? = null
) : ClassVisitor(ASM_API_VERSION_FOR_CLASS_READING), VirtualFileBoundJavaClass, BinaryJavaModifierListOwner, MutableJavaAnnotationOwner {
    /** Used only by the PSI Java view; `null` when [classFile] is not backed by a virtual file. */
    @OptIn(VirtualFileBasedApi::class)
    override val virtualFile: VirtualFile?
        get() = (classFile as? VirtualFileBackedClassFileHandle)?.virtualFile

    override fun isFromSourceCodeInScope(scope: SearchScope): Boolean = false

    override val annotations: MutableCollection<JavaAnnotation> = mutableListOf()
}

internal const val ASM_API_VERSION_FOR_CLASS_READING = Opcodes.API_VERSION

interface BinaryClassFileHandle {
    fun readBytes(): ByteArray
}

interface VirtualFileBackedClassFileHandle : BinaryClassFileHandle {
    @VirtualFileBasedApi
    val virtualFile: VirtualFile
}

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.CONSTRUCTOR)
annotation class VirtualFileBasedApi

interface VirtualFileBoundJavaClass : JavaClass {
    val virtualFile: VirtualFile?
    fun isFromSourceCodeInScope(scope: SearchScope): Boolean
}

interface JavaClass {
    val fqName: FqName?
    val outerClass: JavaClass?
}

internal interface BinaryJavaModifierListOwner {
    val access: Int
}

interface MutableJavaAnnotationOwner {
    val annotations: MutableCollection<JavaAnnotation>
}

interface JavaAnnotation
class FqName
class ClassifierResolutionContext private constructor()
class BinaryClassSignatureParser
