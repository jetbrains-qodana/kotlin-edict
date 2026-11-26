annotation class Builder {
    annotation class Default
}

var counter = 0
fun next(): Int = ++counter

@Builder
class Entity(
    // Not evaluatable at compile time: calls a function
    @Builder.Default val value: Int = next(),
)
