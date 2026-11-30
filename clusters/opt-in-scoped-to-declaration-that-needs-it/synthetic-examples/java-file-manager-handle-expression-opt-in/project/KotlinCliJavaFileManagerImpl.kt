package edict.examples.javafilemanager

@RequiresOptIn(
    message = "Reads classes through IntelliJ Platform VirtualFiles; prefer BinaryClassFileHandle",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.CONSTRUCTOR)
annotation class VirtualFileBasedApi

abstract class VirtualFile
interface BinaryClassFileHandle
interface VirtualFileBackedClassFileHandle : BinaryClassFileHandle {
    @VirtualFileBasedApi
    val virtualFile: VirtualFile
}

@VirtualFileBasedApi
val BinaryClassFileHandle.virtualFile: VirtualFile
    get() = (this as VirtualFileBackedClassFileHandle).virtualFile

class FqName {
    fun asString(): String = TODO()
}
class ClassId(val relativeClassName: FqName)
abstract class GlobalSearchScope
interface PsiClass
interface PsiFile
interface PsiClassOwner : PsiFile
abstract class PsiManager {
    abstract fun findFile(file: VirtualFile): PsiFile?
}
open class CoreJavaFileManager(psiManager: PsiManager)
interface KotlinCliJavaFileManager

enum class PhaseSideType { FindJavaClass }
class PerformanceManager {
    fun <T> measureSideTime(phaseSideType: PhaseSideType, block: () -> T): T = block()
}

fun <T> PerformanceManager?.tryMeasureSideTime(phaseSideType: PhaseSideType, block: () -> T): T {
    return if (this == null) block() else measureSideTime(phaseSideType, block)
}

class KotlinCliJavaFileManagerImpl(private val myPsiManager: PsiManager) : CoreJavaFileManager(myPsiManager), KotlinCliJavaFileManager {
    private var perfManager: PerformanceManager? = null

    fun initialize(perfManager: PerformanceManager?) {
        this.perfManager = perfManager
    }

    private fun findPsiClass(classId: ClassId, searchScope: GlobalSearchScope): PsiClass? {
        return perfManager.tryMeasureSideTime(PhaseSideType.FindJavaClass) {
            val classFile = findFileForTopLevelClass(classId, searchScope)
            (@OptIn(VirtualFileBasedApi::class) classFile?.virtualFile)?.findPsiClassInVirtualFile(classId.relativeClassName.asString())
        }
    }

    private fun findFileForTopLevelClass(classId: ClassId, searchScope: GlobalSearchScope): BinaryClassFileHandle? = TODO()

    private fun VirtualFile.findPsiClassInVirtualFile(classNameWithInnerClasses: String): PsiClass? {
        val file = myPsiManager.findFile(this) as? PsiClassOwner ?: return null
        return findClassInPsiFile(classNameWithInnerClasses, file)
    }

    companion object {
        private fun findClassInPsiFile(classNameWithInnerClassesDotSeparated: String, file: PsiClassOwner): PsiClass? = TODO()
    }
}
