package org.jetbrains.kotlin.buildtools.internal.arguments

@Target(AnnotationTarget.CLASS)
internal annotation class Serializable

@Serializable
internal sealed class Jsr305Impl {
    abstract val mode: Mode

    @Serializable
    class Global(override val mode: Mode) : Jsr305Impl()

    enum class Mode { STRICT }
}
