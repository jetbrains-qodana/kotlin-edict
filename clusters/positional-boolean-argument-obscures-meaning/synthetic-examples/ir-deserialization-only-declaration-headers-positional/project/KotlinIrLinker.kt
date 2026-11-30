package org.jetbrains.kotlin.backend.common.serialization

enum class DeserializationStrategy(
    val onDemand: Boolean,
    val needBodies: Boolean,
    val explicitlyExported: Boolean,
    val theWholeWorld: Boolean,
    val inlineBodies: Boolean
) : DeserializationStrategyResolver {
    ONLY_DECLARATION_HEADERS(false, false, false, false, false);

    override fun invoke(filePath: String) = this
}

fun interface DeserializationStrategyResolver {
    operator fun invoke(filePath: String): DeserializationStrategy
}
