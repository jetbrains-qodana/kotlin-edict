package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.types.KaFirBuiltinFunctionTypeFamilies
import org.jetbrains.kotlin.analysis.api.internals.KaInternalsTypeInformationProvider
import org.jetbrains.kotlin.analysis.api.lifetime.assertIsValidAndAccessible
import org.jetbrains.kotlin.analysis.api.types.KaBuiltinFunctionTypeFamilies

@OptIn(KaImplementationDetail::class)
internal abstract class KaFirTypeInformationProvider :
    KaFirSessionComponent(), KaInternalsTypeInformationProvider {

    override fun builtinFunctionTypeFamilies(): KaBuiltinFunctionTypeFamilies {
        analysisSession.token.assertIsValidAndAccessible()
        return KaFirBuiltinFunctionTypeFamilies
    }
}
