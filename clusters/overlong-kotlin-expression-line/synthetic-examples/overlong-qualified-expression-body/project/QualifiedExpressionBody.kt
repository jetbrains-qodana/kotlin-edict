package org.jetbrains.kotlin.gradle.idea.proto.generated.tcs

fun IdeaKotlinResolvedBinaryDependencyProto.copy(
    block: IdeaKotlinResolvedBinaryDependencyProtoKt.Dsl.() -> Unit,
): IdeaKotlinResolvedBinaryDependencyProto =
    `org.jetbrains.kotlin.gradle.idea.proto.generated.tcs`.IdeaKotlinResolvedBinaryDependencyProtoKt.Dsl._create(this.toBuilder()).apply { block() }._build()

class IdeaKotlinResolvedBinaryDependencyProto(private val coordinate: String) {
    fun toBuilder(): Builder = Builder(coordinate)

    class Builder(var coordinate: String) {
        fun build() = IdeaKotlinResolvedBinaryDependencyProto(coordinate)
    }
}

object IdeaKotlinResolvedBinaryDependencyProtoKt {
    class Dsl private constructor(private val builder: IdeaKotlinResolvedBinaryDependencyProto.Builder) {
        fun _build(): IdeaKotlinResolvedBinaryDependencyProto = builder.build()

        companion object {
            fun _create(builder: IdeaKotlinResolvedBinaryDependencyProto.Builder): Dsl = Dsl(builder)
        }
    }
}
