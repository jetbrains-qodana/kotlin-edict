annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // Not evaluatable at compile time: calls a function.
    // The builder calculates it when build() is called (no instance access).
    @Builder.Default val value: Int = next(),
)
