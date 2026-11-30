package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.types.KaFirType
import org.jetbrains.kotlin.analysis.api.internals.KaInternalsTypeInformationProvider
import org.jetbrains.kotlin.analysis.api.lifetime.withValidityAssertion
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.fir.types.canBeNull

@OptIn(KaImplementationDetail::class)
internal abstract class KaFirTypeInformationProvider :
    KaFirSessionComponent(), KaInternalsTypeInformationProvider {

    override fun isNullable(type: KaType): Boolean = type.withValidityAssertion {
        (type as KaFirType).coneType.canBeNull(analysisSession.firSession)
    }
}
