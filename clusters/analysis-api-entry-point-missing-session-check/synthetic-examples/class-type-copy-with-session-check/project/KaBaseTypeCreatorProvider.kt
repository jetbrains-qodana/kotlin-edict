package org.jetbrains.kotlin.analysis.api.impl.base.components

import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.internals.KaInternalsTypeCreatorProvider
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.lifetime.withValidityAssertion
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.typeCreation.KaClassTypeBuilder
import org.jetbrains.kotlin.analysis.api.types.typeCreation.KaTypeCreator
import org.jetbrains.kotlin.analysis.api.types.typeCreation.typeCreator as sessionTypeCreator

@KaImplementationDetail
abstract class KaBaseTypeCreatorProvider<T : KaSession> : KaBaseSessionComponent<T>(), KaInternalsTypeCreatorProvider {
    @KaExperimentalApi
    override fun <T : KaClassType> copy(type: T, init: KaClassTypeBuilder.() -> Unit): KaClassType = withValidityAssertion {
        with(analysisSession) {
            val sourceSymbol = type.symbol
            val sourceIsMarkedNullable = type.isMarkedNullable
            val sourceAnnotationClassIds = type.annotations.classIds.toList()
            val sourceTypeArguments = type.typeArguments

            typeCreator.classType(sourceSymbol) {
                isMarkedNullable = sourceIsMarkedNullable
                typeArguments { sourceTypeArguments }
                annotations(sourceAnnotationClassIds)
                init()
            } as KaClassType
        }
    }
}

@KaExperimentalApi
private val KaSession.typeCreator: KaTypeCreator
    get() = context(this) { sessionTypeCreator }

@KaImplementationDetail
abstract class KaBaseSessionComponent<T : KaSession> : KaSessionComponent {
    abstract val analysisSessionProvider: () -> T

    val analysisSession: T
        get() = analysisSessionProvider()

    final override val token: KaLifetimeToken
        get() = analysisSession.token
}

interface KaSessionComponent : KaLifetimeOwner
