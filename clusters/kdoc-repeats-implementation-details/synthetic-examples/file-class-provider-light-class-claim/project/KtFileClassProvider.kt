package org.jetbrains.kotlin.psi

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiManager
import com.intellij.psi.SingleRootFileViewProvider
import com.intellij.psi.impl.compiled.ClsClassImpl
import org.jetbrains.kotlin.idea.KotlinLanguage

/**
 * A service that computes the Java light classes exposed by a [KtFile] (its file facade class and top-level class declarations).
 */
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
