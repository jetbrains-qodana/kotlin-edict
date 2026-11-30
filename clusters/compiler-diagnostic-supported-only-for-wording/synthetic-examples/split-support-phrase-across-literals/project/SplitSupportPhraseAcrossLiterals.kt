package org.jetbrains.kotlin.fir.analysis.diagnostics.native

import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap
import org.jetbrains.kotlin.fir.analysis.diagnostics.native.FirNativeErrors.VARIADIC_C_SPREAD_IS_SUPPORTED_ONLY_FOR_ARRAYOF

private fun registerSpreadDiagnostic(map: KtDiagnosticFactoryToRendererMap) {
    map.put(
        VARIADIC_C_SPREAD_IS_SUPPORTED_ONLY_FOR_ARRAYOF,
        "A spread argument in a C call is supported" +
            " only for explicitly listed array constructors.",
    )
}
