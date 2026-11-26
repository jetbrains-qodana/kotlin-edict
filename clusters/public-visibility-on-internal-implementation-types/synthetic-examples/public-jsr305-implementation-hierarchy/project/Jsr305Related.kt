package org.jetbrains.kotlin.buildtools.internal.arguments

import org.jetbrains.kotlin.buildtools.api.arguments.Jsr305

public sealed class Jsr305Impl {
    public abstract val mode: Mode

    public class Global(override val mode: Mode) : Jsr305Impl()

    public class UnderMigration(override val mode: Mode) : Jsr305Impl()

    public class SpecificAnnotation(public val fqName: String, override val mode: Mode) : Jsr305Impl() {
        public val annotationFqName: String = "@$fqName"
    }

    public enum class Mode(
        public val stringValue: String,
    ) {
        IGNORE(stringValue = "ignore"),
        STRICT(stringValue = "strict"),
        WARN(stringValue = "warn");

        internal fun toApi(): Jsr305.Mode = Jsr305.Mode.valueOf(name)
    }

    internal fun toApi(): Jsr305 = when (this) {
        is Global -> Jsr305.Global(mode.toApi())
        is SpecificAnnotation -> Jsr305.SpecificAnnotation(fqName, mode.toApi())
        is UnderMigration -> Jsr305.UnderMigration(mode.toApi())
    }
}

internal fun Jsr305.Mode.toImpl(): Jsr305Impl.Mode = Jsr305Impl.Mode.valueOf(name)

internal fun Jsr305.toImpl(): Jsr305Impl = when (this) {
    is Jsr305.Global -> Jsr305Impl.Global(mode.toImpl())
    is Jsr305.SpecificAnnotation -> Jsr305Impl.SpecificAnnotation(fqName, mode.toImpl())
    is Jsr305.UnderMigration -> Jsr305Impl.UnderMigration(mode.toImpl())
}
