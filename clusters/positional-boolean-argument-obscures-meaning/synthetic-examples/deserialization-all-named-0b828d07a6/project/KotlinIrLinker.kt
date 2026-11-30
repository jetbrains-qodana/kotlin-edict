package org.jetbrains.kotlin.backend.common.serialization

enum class DeserializationStrategy(
    val onDemand: Boolean = false,
    val needBodies: Boolean = false,
    val explicitlyExported: Boolean = false,
    val theWholeWorld: Boolean = false,
    val inlineBodies: Boolean = false,
) : DeserializationStrategyResolver {
    ALL(needBodies = true, explicitlyExported = true, theWholeWorld = true, inlineBodies = true);

    override fun invoke(filePath: String) = this
}

fun interface DeserializationStrategyResolver {
    operator fun invoke(filePath: String): DeserializationStrategy
}
