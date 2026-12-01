package org.jetbrains.kotlin.analysis.api.fir.types

import org.jetbrains.kotlin.analysis.api.types.*
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.fir.types.ConeClassLikeTypeImpl

internal abstract class ConeClassLikeTypeImportExample(
    override val coneType: ConeClassLikeTypeImpl,
) : KaFunctionType(), KaFirType {
    override fun toString() = coneType.renderForDebugging()
}
