package org.jetbrains.kotlin.fir.declarations.impl

import org.jetbrains.kotlin.descriptors.EffectiveVisibility
import org.jetbrains.kotlin.descriptors.Modality.FINAL
import org.jetbrains.kotlin.descriptors.Visibilities

private class SyntheticLocalStatus : FirResolvedCallableDeclarationStatusImpl(
    Visibilities.Local,
    FINAL,
    EffectiveVisibility.Local,
)
