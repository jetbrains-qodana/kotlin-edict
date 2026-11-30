package org.jetbrains.kotlin.analysis.api.fir.diagnostics

import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import kotlin.reflect.KClass

@KaUnstableDiagnosticApi
@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaCompilerPluginDiagnostic0 : KaFirDiagnostic<PsiElement> {
    override val diagnosticClass: KClass<KaCompilerPluginDiagnostic0>
        get() = KaCompilerPluginDiagnostic0::class
}
