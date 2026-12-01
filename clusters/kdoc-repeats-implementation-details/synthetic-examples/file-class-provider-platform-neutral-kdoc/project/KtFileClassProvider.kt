package org.jetbrains.kotlin.psi

interface KtFileClassProvider {
    /**
     * Returns the Java classes of [file], or an empty array if the platform provides none for it.
     */
    fun getFileClasses(file: KtFile): Array<PsiClass>
}

internal class KotlinStandaloneFileClassProvider(private val project: Project) : KtFileClassProvider {
    override fun getFileClasses(file: KtFile): Array<PsiClass> {
        if (file !is KtClsFile) return PsiClass.EMPTY_ARRAY
        val virtualFile = file.virtualFile ?: return PsiClass.EMPTY_ARRAY

        val classOrObject = file.declarations.filterIsInstance<KtClassOrObject>().singleOrNull()
        val javaClass = DecompiledLightClassesFactory.createClsJavaClassFromVirtualFile(file, virtualFile, classOrObject, project)
            ?: return PsiClass.EMPTY_ARRAY

        return arrayOf(javaClass)
    }
}

object DecompiledLightClassesFactory {
    fun createClsJavaClassFromVirtualFile(
        mirrorFile: KtFile,
        classFile: VirtualFile,
        correspondingClassOrObject: KtClassOrObject?,
        project: Project,
    ): ClsClassImpl? = TODO()
}

interface PsiClass {
    companion object {
        val EMPTY_ARRAY: Array<PsiClass> = emptyArray()
    }
}

open class ClsClassImpl : PsiClass
interface Project
abstract class VirtualFile
interface KtDeclaration
interface KtClassOrObject : KtDeclaration

interface FileViewProvider {
    val virtualFile: VirtualFile?
    val declarations: List<KtDeclaration>
}

class KotlinDecompiledFileViewProvider(
    override val virtualFile: VirtualFile?,
    override val declarations: List<KtDeclaration>,
) : FileViewProvider

@RequiresOptIn("Internal API which should not be used outside the Kotlin PSI API implementation modules as it does not have any compatibility guarantees")
annotation class KtImplementationDetail

@SubclassOptInRequired(KtImplementationDetail::class)
open class KtFile(viewProvider: FileViewProvider, isCompiled: Boolean) {
    val virtualFile: VirtualFile? = viewProvider.virtualFile
    val declarations: List<KtDeclaration> = viewProvider.declarations
}

@SubclassOptInRequired(KtImplementationDetail::class)
abstract class KtDecompiledFile(provider: KotlinDecompiledFileViewProvider) : KtFile(provider, true)

@OptIn(KtImplementationDetail::class)
class KtClsFile(provider: KotlinDecompiledFileViewProvider) : KtDecompiledFile(provider)
