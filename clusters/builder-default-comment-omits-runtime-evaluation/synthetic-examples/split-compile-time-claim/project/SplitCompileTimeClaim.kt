annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // This value is not evaluatable
    // at compile time
    @Builder.Default val value: Int = next(),
)
