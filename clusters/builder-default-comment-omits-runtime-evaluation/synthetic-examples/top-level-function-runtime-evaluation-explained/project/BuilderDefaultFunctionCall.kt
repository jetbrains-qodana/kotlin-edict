annotation class Builder {
    annotation class Default
}

var counter = 0
fun next(): Int = ++counter

@Builder
class Entity(
    // Not evaluatable at compile time: calls a function,
    // however builder in runtime may calculate it (no instance access)
    @Builder.Default val value: Int = next(),
)
