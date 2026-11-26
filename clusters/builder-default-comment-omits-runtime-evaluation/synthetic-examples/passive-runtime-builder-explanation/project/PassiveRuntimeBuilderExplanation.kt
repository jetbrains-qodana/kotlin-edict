annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // Not evaluatable at compile time: calls a function.
    // At runtime, the value is calculated by the builder.
    @Builder.Default val value: Int = next(),
)
