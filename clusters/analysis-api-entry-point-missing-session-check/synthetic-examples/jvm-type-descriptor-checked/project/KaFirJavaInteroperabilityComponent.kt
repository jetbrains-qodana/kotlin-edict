package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.lifetime.assertIsValidAndAccessible
import org.jetbrains.kotlin.analysis.api.fir.utils.coneType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.fir.backend.jvm.FirJvmTypeMapper
import org.jetbrains.kotlin.load.kotlin.TypeMappingMode

internal class KaFirJavaInteroperabilityComponent(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent(), KaInternalsJavaInteroperabilityComponent {
    private val jvmTypeMapper: FirJvmTypeMapper by lazy { createFirJvmTypeMapper(analysisSession = analysisSession) }

    override fun mapToJvmTypeDescriptor(type: KaType): String = entryPointImplementation {
        jvmTypeMapper.mapType(type.coneType, TypeMappingMode.DEFAULT, sw = null, unresolvedQualifierRemapper = null).descriptor
    }
}

@KaImplementationDetail
@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaInternalsJavaInteroperabilityComponent {
    public fun mapToJvmTypeDescriptor(type: KaType): String
}

internal abstract class KaFirSessionComponent : KaFirSessionBoundOwner {
    abstract val analysisSessionProvider: () -> KaFirSession

    final override val analysisSession: KaFirSession
        get() = analysisSessionProvider()
}

internal interface KaFirSessionBoundOwner : KaLifetimeOwner {
    val analysisSession: KaFirSession

    override val token: KaLifetimeToken
        get() = analysisSession.token
}

internal inline fun <R> KaFirSessionBoundOwner.entryPointImplementation(action: context(KaFirSession) () -> R): R {
    assertIsValidAndAccessible()
    return action(analysisSession)
}
