package org.jetbrains.kotlin.buildtools.internal.arguments

@Target(AnnotationTarget.CLASS)
internal annotation class Serializable

@Serializable
internal class NullabilityAnnotationImpl(
    val fqName: String,
    val mode: Mode,
) {
    val annotationFqName: String = "@$fqName"

    enum class Mode { STRICT }
}
