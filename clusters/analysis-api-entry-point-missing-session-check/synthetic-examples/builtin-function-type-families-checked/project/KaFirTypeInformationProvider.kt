@file:OptIn(KaImplementationDetail::class)

package org.jetbrains.kotlin.analysis.api.fir.components

internal class KaFirTypeInformationProvider(
    override val analysisSessionProvider: () -> KaFirSession
) : KaFirSessionComponent(), KaInternalsTypeInformationProvider {
    override fun builtinFunctionTypeFamilies(): KaBuiltinFunctionTypeFamilies = entryPointImplementation {
        KaFirBuiltinFunctionTypeFamilies
    }
}

@KaImplementationDetail
@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaInternalsTypeInformationProvider {
    public fun builtinFunctionTypeFamilies(): KaBuiltinFunctionTypeFamilies
}

@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaBuiltinFunctionTypeFamilies

internal object KaFirBuiltinFunctionTypeFamilies : KaBuiltinFunctionTypeFamilies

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

@Suppress("AnalysisApiMissingLifetimeCheck", "DEPRECATION")
internal class KaFirSession private constructor(override val token: KaLifetimeToken) : KaSession

@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaSession : KaLifetimeOwner

@KaSpi
public interface KaLifetimeOwner {
    public val token: KaLifetimeToken
}

@Suppress("NOTHING_TO_INLINE")
public inline fun KaLifetimeOwner.assertIsValidAndAccessible() {
    token.assertIsValidAndAccessible()
}

@SubclassOptInRequired(KaPlatformInterface::class)
public abstract class KaLifetimeToken {
    public abstract fun isValid(): Boolean
    public abstract fun getInvalidationReason(): String
    public abstract fun isAccessible(): Boolean
    public abstract fun getInaccessibilityReason(): String
}

@Suppress("NOTHING_TO_INLINE")
public inline fun KaLifetimeToken.assertIsValidAndAccessible() {
    assertIsValid()
    assertIsAccessible()
}

@OptIn(KaImplementationDetail::class)
@Suppress("NOTHING_TO_INLINE")
public inline fun KaLifetimeToken.assertIsValid() {
    if (!isValid()) {
        throw KaInvalidLifetimeOwnerAccessException("Access to invalid $this: ${getInvalidationReason()}")
    }
}

@OptIn(KaImplementationDetail::class)
@Suppress("NOTHING_TO_INLINE")
public inline fun KaLifetimeToken.assertIsAccessible() {
    if (!isAccessible()) {
        throw KaInaccessibleLifetimeOwnerAccessException("$this is inaccessible: ${getInaccessibilityReason()}")
    }
}

@KaImplementationDetail
@SubclassOptInRequired(KaImplementationDetail::class)
public abstract class KaIllegalLifetimeOwnerAccessException : IllegalStateException()

@KaImplementationDetail
public class KaInvalidLifetimeOwnerAccessException(override val message: String) : KaIllegalLifetimeOwnerAccessException()

@KaImplementationDetail
public class KaInaccessibleLifetimeOwnerAccessException(override val message: String) : KaIllegalLifetimeOwnerAccessException()

@RequiresOptIn
public annotation class KaImplementationDetail

@RequiresOptIn
public annotation class KaPlatformInterface

@Target(AnnotationTarget.CLASS)
public annotation class KaSpi
