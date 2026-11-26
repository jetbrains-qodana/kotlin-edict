annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    @Builder.Default val value: Int = next(), // Not evaluatable at compile time
)
