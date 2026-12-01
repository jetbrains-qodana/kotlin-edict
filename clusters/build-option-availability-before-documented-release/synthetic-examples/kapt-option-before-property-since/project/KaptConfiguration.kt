package org.jetbrains.kotlin.buildtools.api

/**
 * Represents the configuration for the Kotlin Annotation Processing Tool (KAPT).
 *
 * @since 2.5.20
 */
@ExperimentalBuildToolsApi
public interface KaptConfiguration {
    public class Option<V> internal constructor(
        id: String,
        public val availableSinceVersion: KotlinReleaseVersion,
    ) : BaseOption<V>(id)

    public companion object {
        /**
         * Put initializers on fields when corresponding primary constructor parameters have a default value specified.
         *
         * @since 2.5.20
         */
        @JvmField
        public val DUMP_DEFAULT_PARAMETER_VALUES: Option<Boolean> = Option("dumpDefaultParameterValues", KotlinReleaseVersion(2, 5, 0))
    }
}

@RequiresOptIn
public annotation class ExperimentalBuildToolsApi

@ExperimentalBuildToolsApi
public abstract class BaseOption<V>(public val id: String)

public class KotlinReleaseVersion(public val major: Int, public val minor: Int, public val patch: Int) : Comparable<KotlinReleaseVersion> {
    private fun toKotlinVersion(): KotlinVersion = KotlinVersion(major, minor, patch)

    override fun compareTo(other: KotlinReleaseVersion): Int = toKotlinVersion().compareTo(other.toKotlinVersion())

    override fun toString(): String = "$major.$minor.$patch"
}
