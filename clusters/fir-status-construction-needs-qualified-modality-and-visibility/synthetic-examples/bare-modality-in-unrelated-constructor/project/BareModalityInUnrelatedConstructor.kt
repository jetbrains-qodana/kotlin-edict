package org.jetbrains.kotlin.fir.declarations.impl

import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.descriptors.Modality.FINAL
import org.jetbrains.kotlin.descriptors.Visibility
import org.jetbrains.kotlin.descriptors.Visibilities

private data class DeclarationDefaults(val visibility: Visibility, val modality: Modality)

private val localDefaults = DeclarationDefaults(Visibilities.Local, FINAL)
