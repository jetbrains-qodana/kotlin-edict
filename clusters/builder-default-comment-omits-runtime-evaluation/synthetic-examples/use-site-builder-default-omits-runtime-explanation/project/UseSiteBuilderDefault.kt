@Target(AnnotationTarget.CLASS)
annotation class Builder {
    @Target(AnnotationTarget.FIELD)
    annotation class Default
}

fun next(): Int = 1

@Builder
class Entity(
    // Not evaluatable at compile time: calls a function
    @field:Builder.Default val value: Int = next(),
)
