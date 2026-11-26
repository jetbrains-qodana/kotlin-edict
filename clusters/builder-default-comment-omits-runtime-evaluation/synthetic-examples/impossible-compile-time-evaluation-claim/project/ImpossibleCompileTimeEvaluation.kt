annotation class Builder {
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // Compile-time evaluation is impossible for this function call
    @Builder.Default val value: Int = next(),
)
