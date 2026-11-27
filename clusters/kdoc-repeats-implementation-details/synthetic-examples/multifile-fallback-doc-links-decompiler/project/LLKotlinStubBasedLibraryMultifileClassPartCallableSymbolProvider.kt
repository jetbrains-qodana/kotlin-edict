package org.jetbrains.kotlin.analysis.low.level.api.fir.symbolProviders

import org.jetbrains.kotlin.analysis.low.level.api.fir.stubBased.deserialization.JvmAndBuiltinsDeserializedContainerSourceProvider
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.caches.firCachesFactory
import org.jetbrains.kotlin.fir.declarations.FirDeclarationOrigin
import org.jetbrains.kotlin.fir.symbols.impl.FirCallableSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirPropertySymbol
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.JvmStandardClassIds
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty

/**
 * This class provides fallback symbols for top-level callables from synthetic multifile class part
 * ([MULTIFILE_CLASS_PART][org.jetbrains.kotlin.load.kotlin.header.KotlinClassHeader.Kind.MULTIFILE_CLASS_PART]).
 * @see org.jetbrains.kotlin.analysis.decompiler.stub.file.ClsClassFinder.isKotlinInternalCompiledFile
 * @see addCallableIfNeeded
 **/
internal class LLKotlinStubBasedLibraryMultifileClassPartCallableSymbolProvider(val session: FirSession) {
    private val fallbackFunctionCache = session.firCachesFactory.createCache<KtNamedFunction, FirNamedFunctionSymbol?, CallableId> { function, callableId ->
        LLKotlinStubBasedLibrarySymbolProvider.loadFunction(
            function, callableId, FirDeclarationOrigin.Library, JvmAndBuiltinsDeserializedContainerSourceProvider, session,
        )
    }
    private val fallbackPropertyCache = session.firCachesFactory.createCache<KtProperty, FirPropertySymbol?, CallableId> { property, callableId ->
        LLKotlinStubBasedLibrarySymbolProvider.loadProperty(
            property, callableId, FirDeclarationOrigin.Library, JvmAndBuiltinsDeserializedContainerSourceProvider, session,
        )
    }

    fun addCallableIfNeeded(
        callableCandidates: MutableList<FirCallableSymbol<*>>,
        packageFqName: FqName,
        shortName: Name,
        callableDeclaration: KtCallableDeclaration,
    ) {
        val fileName = callableDeclaration.containingKtFile.virtualFile?.nameWithoutExtension ?: return
        if (!fileName.endsWith("Kt") || JvmStandardClassIds.MULTIFILE_PART_NAME_DELIMITER !in fileName) {
            return
        }

        val callableId = CallableId(packageFqName, shortName)
        val symbol = when (callableDeclaration) {
            is KtNamedFunction -> fallbackFunctionCache.getValue(callableDeclaration, callableId)
            is KtProperty -> fallbackPropertyCache.getValue(callableDeclaration, callableId)
            else -> null
        }
        symbol?.let(callableCandidates::add)
    }
}
