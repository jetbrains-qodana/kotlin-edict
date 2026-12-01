package org.jetbrains.kotlin.buildtools.api.js.operations.examples

/**
 * @since 2.5.0
 */
@ExperimentalBuildToolsApi
public interface JsDtsGenerationOperation : BuildOperation<CompilationResult> {
    public class Option<V> internal constructor(id: String, public val availableSinceVersion: KotlinReleaseVersion) : BaseOption<V>(id)

    public companion object {
        /**
         * Whether suspend lambdas are exportable.
         */
        @JvmField
        public val EXPORT_SUSPEND_LAMBDAS: Option<Boolean> = Option("EXPORT_SUSPEND_LAMBDAS", KotlinReleaseVersion(2, 5, 0))

        /**
         * Whether suspend functions are compiled as ES generators. Must match the JS linking `-Xes-generators`.
         * Exporting suspend lambdas (see [EXPORT_SUSPEND_LAMBDAS]) is only supported when this option is enabled.
         */
        @JvmField
        public val COMPILE_SUSPEND_AS_JS_GENERATOR: Option<Boolean> = Option("COMPILE_SUSPEND_AS_JS_GENERATOR", KotlinReleaseVersion(2, 5, 20))
    }
}

@RequiresOptIn("This part of the Build Tools API is experimental and might change in the future releases")
public annotation class ExperimentalBuildToolsApi

@ExperimentalBuildToolsApi
public interface BuildOperation<R>

public enum class CompilationResult {
    COMPILATION_SUCCESS, COMPILATION_ERROR, COMPILATION_OOM_ERROR, COMPILER_INTERNAL_ERROR,
}

@ExperimentalBuildToolsApi
public abstract class BaseOption<V>(public val id: String) {
    override fun toString(): String = id
}

public class KotlinReleaseVersion(public val major: Int, public val minor: Int, public val patch: Int) : Comparable<KotlinReleaseVersion> {
    private fun toKotlinVersion(): KotlinVersion = KotlinVersion(major, minor, patch)

    override fun compareTo(other: KotlinReleaseVersion): Int = toKotlinVersion().compareTo(other.toKotlinVersion())

    override fun toString(): String = "$major.$minor.$patch"
}
