package org.jetbrains.kotlin.psi

import com.intellij.psi.PsiClass

/**
 * A service that computes the Java classes of a [KtFile]: the [PsiClass]es for the JVM classes that correspond to the file, such as its
 * file facade class and top-level classes.
 *
 * It backs [KtFile.getClasses]. The implementation is supplied by the platform, since it depends on the analysis environment: for example,
 * the classes may be light classes built from the Kotlin declarations or, for a compiled file, Java classes built from its class file.
 */
interface KtFileClassProvider {
    fun getFileClasses(file: KtFile): Array<PsiClass>
}
