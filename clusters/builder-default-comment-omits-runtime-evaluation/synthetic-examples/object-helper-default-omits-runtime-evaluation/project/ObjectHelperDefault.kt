annotation class Builder {
    annotation class Default
}

object Defaults {
    fun nextValue(): Int = 1
}

@Builder
class Entity(
    // Not evaluatable at compile time: calls an object helper
    @Builder.Default val value: Int = Defaults.nextValue(),
)
