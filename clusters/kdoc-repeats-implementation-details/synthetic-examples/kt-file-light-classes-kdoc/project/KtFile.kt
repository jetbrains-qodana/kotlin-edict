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

/**
 * The root of the PSI tree for a Kotlin source or script file.
 *
 * A [KtFile] holds the file's package directive, imports, and top-level declarations (see [KtCommonFile] for that shared structure). On top
 * of that, it implements the platform's [PsiClassOwner], so it can expose the file's Kotlin declarations to Java-facing tooling as light
 * [PsiClass]es (for example, the file facade class and top-level class declarations).
 */
@SubclassOptInRequired(KtImplementationDetail::class)
open class KtFile(viewProvider: FileViewProvider, isCompiled: Boolean) : @Suppress("DEPRECATION") KtCommonFile(viewProvider, isCompiled),
    PsiClassOwner {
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
