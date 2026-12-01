package org.jetbrains.kotlin.buildtools.api

public class KotlinReleaseVersion(public val major: Int, public val minor: Int, public val patch: Int)

public abstract class BaseOption<V>(public val id: String)

public class DaemonPolicy {
    public class Option<V> internal constructor(
        id: String,
        public val availableSinceVersion: KotlinReleaseVersion,
    ) : BaseOption<V>(id)

    public companion object {
        /**
         * The maximum number of daemon log files to retain.
         *
         * @since 2.4.0
         */
        @JvmField
        public val LOGS_FILE_COUNT_LIMIT: Option<Int?> = Option("LOGS_FILE_COUNT_LIMIT", KotlinReleaseVersion(2, 4, 0))
    }
}
