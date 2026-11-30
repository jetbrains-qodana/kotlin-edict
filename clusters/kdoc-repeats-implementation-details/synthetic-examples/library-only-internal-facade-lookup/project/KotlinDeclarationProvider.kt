package org.jetbrains.kotlin.analysis.api.platform.declarations

import org.jetbrains.kotlin.analysis.api.KaPlatformInterface
import org.jetbrains.kotlin.analysis.api.platform.KotlinComposableProvider
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtFile

@KaPlatformInterface
public interface KotlinDeclarationProvider : KotlinComposableProvider {
    public fun findFilesForFacadeByPackage(packageFqName: FqName): Collection<KtFile>

    public fun findFilesForFacade(facadeFqName: FqName): Collection<KtFile>

    /**
     * Currently we want only classes from libraries.
     */
    public fun findInternalFilesForFacade(facadeFqName: FqName): Collection<KtFile>
}
