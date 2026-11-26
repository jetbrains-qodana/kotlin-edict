annotation class Builder {
    annotation class Default
}

@Builder
class Entity(
    @Builder.Default val a: Int = 1,
    // Not evaluatable at compile time: refers to an earlier parameter
    @Builder.Default val b: Int = a + 1,
)
