package org.jetbrains.kotlin.light.classes.symbol.classes

import com.intellij.psi.PsiManager
import com.intellij.psi.StubBasedPsiElement
import com.intellij.psi.stubs.IStubElementType
import com.intellij.psi.stubs.StubElement
import com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.analysis.api.projectStructure.KaModule
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.pointers.KaSymbolPointer
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.stubs.KotlinClassOrObjectStub

internal abstract class SymbolLightClassForClassLike<SType : KaClassSymbol> protected constructor(
    val classOrObjectDeclaration: KtClassOrObject?,
    val classSymbolPointer: KaSymbolPointer<SType>,
    ktModule: KaModule,
    manager: PsiManager,
) : SymbolLightClassBase(ktModule, manager),
    StubBasedPsiElement<KotlinClassOrObjectStub<out KtClassOrObject>> {
    /**
     * Kotlin element types are not [IStubElementType]s anymore, so this deprecated accessor cannot be implemented.
     * The call is delegated to the declaration to fail with the platform diagnostic pointing at [getIElementType].
     */
    @Deprecated("Deprecated stub API", ReplaceWith("iElementType"))
    @Suppress("DEPRECATION")
    override fun getElementType(): IStubElementType<out StubElement<*>, *>? = classOrObjectDeclaration?.elementType

    override fun getIElementType(): IElementType? = classOrObjectDeclaration?.iElementType
    override fun getStub(): KotlinClassOrObjectStub<out KtClassOrObject>? = classOrObjectDeclaration?.stub
}
