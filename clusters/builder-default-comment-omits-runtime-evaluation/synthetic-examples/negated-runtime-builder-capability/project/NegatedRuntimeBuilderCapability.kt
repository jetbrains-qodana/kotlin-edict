annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // Not evaluatable at compile time; the builder cannot calculate it at runtime
    @Builder.Default val value: Int = next(),
)
