package org.jetbrains.kotlin.showcase.feedback.builderDefaultCommentOmitsRuntimeEvaluation

annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    /** Not evaluatable at compile time: calls a function. */
    @Builder.Default val value: Int = next(),
)
