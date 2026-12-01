package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.fir.*
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession

internal class FirSessionImportExample(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent()
