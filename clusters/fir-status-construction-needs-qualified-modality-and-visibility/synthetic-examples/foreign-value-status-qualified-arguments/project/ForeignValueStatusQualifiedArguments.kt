package org.jetbrains.kotlin.analysis.low.level.api.fir.compile

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.descriptors.EffectiveVisibility
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.descriptors.Visibilities
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.fir.declarations.*
import org.jetbrains.kotlin.fir.declarations.builder.buildProperty
import org.jetbrains.kotlin.fir.declarations.impl.FirResolvedCallableDeclarationStatusImpl
import org.jetbrains.kotlin.fir.moduleData
import org.jetbrains.kotlin.fir.symbols.impl.FirLocalPropertySymbol
import org.jetbrains.kotlin.fir.types.FirTypeRef
import org.jetbrains.kotlin.name.Name

@KaImplementationDetail
class CodeFragmentScopeProvider(private val session: FirSession) : FirSessionComponent {
    private fun buildForeignValue(variableName: Name, typeRef: FirTypeRef): FirProperty {
        return buildProperty {
            resolvePhase = FirResolvePhase.BODY_RESOLVE
            moduleData = session.moduleData
            origin = FirDeclarationOrigin.ForeignValue
            status = FirResolvedCallableDeclarationStatusImpl(Visibilities.Local, Modality.FINAL, EffectiveVisibility.Local)
            isLocal = true
            returnTypeRef = typeRef
            deprecationsProvider = EmptyDeprecationsProvider
            name = variableName
            isVar = false
            symbol = FirLocalPropertySymbol()
        }
    }
}
