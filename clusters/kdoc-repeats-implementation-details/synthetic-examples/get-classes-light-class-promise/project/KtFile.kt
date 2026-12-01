package org.jetbrains.kotlin.psi

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiClassOwner
import com.intellij.psi.PsiManager
import com.intellij.psi.SingleRootFileViewProvider
import com.intellij.psi.impl.compiled.ClsClassImpl
import org.jetbrains.kotlin.idea.KotlinLanguage

@SubclassOptInRequired(KtImplementationDetail::class)
open class KtFile(viewProvider: FileViewProvider, isCompiled: Boolean) : @Suppress("DEPRECATION") KtCommonFile(viewProvider, isCompiled),
    PsiClassOwner {
    /**
     * Returns the Java light classes that this file contributes, such as the file facade class and any top-level class declarations, or an
     * empty array if none are available.
     */
    override fun getClasses(): Array<PsiClass> {
        val fileClassProvider = project.getService(KtFileClassProvider::class.java)
        return fileClassProvider?.getFileClasses(this) ?: PsiClass.EMPTY_ARRAY
    }

    override fun setPackageName(packageName: String) {}

    @Deprecated(
        message = "getPackageFqName should be used instead",
        replaceWith = ReplaceWith("packageFqName.asString()"),
        level = DeprecationLevel.ERROR,
    )
    override fun getPackageName(): String = packageFqName.asString()
}

interface KtFileClassProvider {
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

@OptIn(KtImplementationDetail::class)
private class KtClsFile(provider: KotlinDecompiledFileViewProvider) : KtDecompiledFile(provider)

@SubclassOptInRequired(KtImplementationDetail::class)
private abstract class KtDecompiledFile(provider: KotlinDecompiledFileViewProvider) : KtFile(provider, true)

private class KotlinDecompiledFileViewProvider(
    manager: PsiManager,
    file: VirtualFile,
    physical: Boolean,
    private val factory: (KotlinDecompiledFileViewProvider) -> KtDecompiledFile?,
) : SingleRootFileViewProvider(manager, file, physical, KotlinLanguage.INSTANCE)

private object DecompiledLightClassesFactory {
    fun createClsJavaClassFromVirtualFile(
        mirrorFile: KtFile,
        classFile: VirtualFile,
        correspondingClassOrObject: KtClassOrObject?,
        project: Project,
    ): ClsClassImpl? = TODO()
}
