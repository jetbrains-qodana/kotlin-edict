package org.jetbrains.kotlin.analysis.api.platform.declarations

import org.jetbrains.kotlin.analysis.api.KaPlatformInterface
import org.jetbrains.kotlin.analysis.api.platform.KotlinComposableProvider
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtFile

@KaPlatformInterface
public interface KotlinDeclarationProvider : KotlinComposableProvider {
    /**
     * Currently we want only classes from libraries ([org.jetbrains.kotlin.analysis.decompiler.psi.file.KtClsFile])
     */
    public fun findInternalFilesForFacade(facadeFqName: FqName): Collection<KtFile>
}
