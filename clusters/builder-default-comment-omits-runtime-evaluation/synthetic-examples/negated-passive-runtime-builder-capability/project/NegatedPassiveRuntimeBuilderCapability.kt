annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // Not evaluatable at compile time. At runtime it is calculated, but not by the builder.
    @Builder.Default val value: Int = next(),
)
