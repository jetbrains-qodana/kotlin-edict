package org.jetbrains.kotlin.psi

@SubclassOptInRequired(KtImplementationDetail::class)
open class KtFile(viewProvider: FileViewProvider, isCompiled: Boolean) : @Suppress("DEPRECATION") KtCommonFile(viewProvider, isCompiled),
    PsiClassOwner {
    /**
     * Returns the Java classes of this file, such as the file facade class and any top-level class declarations, or an empty array if none
     * are available. The classes are provided by the platform via [KtFileClassProvider].
     */
    override fun getClasses(): Array<PsiClass> {
        val fileClassProvider = project.getService(KtFileClassProvider::class.java)
        return fileClassProvider?.getFileClasses(this) ?: PsiClass.EMPTY_ARRAY
    }
}

@RequiresOptIn("Internal API which should not be used outside the Kotlin PSI API implementation modules as it does not have any compatibility guarantees")
annotation class KtImplementationDetail

@Deprecated("Don't use directly, use file.getFileType() instead")
@SubclassOptInRequired(KtImplementationDetail::class)
open class KtCommonFile(viewProvider: FileViewProvider, val isCompiled: Boolean) {
    val project: Project = viewProvider.manager.project
}

interface FileViewProvider {
    val manager: PsiManager
}

interface PsiManager {
    val project: Project
}

interface Project {
    fun <T : Any> getService(serviceClass: Class<T>): T?
}

interface PsiClassOwner {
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
