package org.jetbrains.kotlin.psi

/**
 * The root of the PSI tree for a Kotlin source or script file.
 *
 * A [KtFile] holds the file's package directive, imports, and top-level declarations (see [KtCommonFile] for that shared structure). On top
 * of that, it implements the platform's [PsiClassOwner], so it can expose the file's Kotlin declarations to Java-facing tooling as
 * [PsiClass]es (for example, the file facade class and top-level class declarations).
 *
 * Obtain the containing file of any [KtElement] via [KtPureElement.getContainingKtFile].
 */
@SubclassOptInRequired(KtImplementationDetail::class)
open class KtFile(viewProvider: FileViewProvider, isCompiled: Boolean) : @Suppress("DEPRECATION") KtCommonFile(viewProvider, isCompiled),
    PsiClassOwner {
    override fun getClasses(): Array<PsiClass> {
        val fileClassProvider = project.getService(KtFileClassProvider::class.java)
        return fileClassProvider?.getFileClasses(this) ?: PsiClass.EMPTY_ARRAY
    }
}

@RequiresOptIn("Internal API which should not be used outside the Kotlin PSI API implementation modules as it does not have any compatibility guarantees")
annotation class KtImplementationDetail

@Deprecated("Don't use directly, use file.getFileType() instead")
@SubclassOptInRequired(KtImplementationDetail::class)
open class KtCommonFile(viewProvider: FileViewProvider, val isCompiled: Boolean) : PsiFile, KtDeclarationContainer, KtElement {
    val project: Project = viewProvider.manager.project
    val packageDirective: KtPackageDirective? get() = TODO()
    open val importDirectives: List<KtImportDirective> get() = TODO()
    override fun getDeclarations(): List<KtDeclaration> = TODO()
    override fun getContainingKtFile(): KtFile = this as KtFile
}

interface KtPureElement {
    fun getContainingKtFile(): KtFile
}

@SubclassOptInRequired(KtImplementationDetail::class)
interface KtElement : KtPureElement

interface KtDeclarationContainer {
    fun getDeclarations(): List<KtDeclaration>
}

class KtPackageDirective
class KtImportDirective
interface KtDeclaration

interface FileViewProvider {
    val manager: PsiManager
}

interface PsiManager {
    val project: Project
}

interface Project {
    fun <T : Any> getService(serviceClass: Class<T>): T?
}

interface PsiFile

interface PsiClassOwner : PsiFile {
    fun getClasses(): Array<PsiClass>
}

interface PsiClass {
    companion object {
        val EMPTY_ARRAY: Array<PsiClass> = emptyArray()
    }
}

interface KtFileClassProvider {
    fun getFileClasses(file: KtFile): Array<PsiClass>
}
