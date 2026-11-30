data class Instant(val epochMilliseconds: Long)

interface Clock {
    fun now(): Instant

    /**
     * The [Clock] instance that queries the platform-specific system clock.
     *
     * Successive calls to [now] will not necessarily return increasing [Instant] values.
     * For example, when using [Clock.System], the following could happen:
     * - [now] returns `2023-01-02T22:35:01Z`.
     * - The system adjusts its clock.
     * - [now] returns `2023-01-02T22:32:05Z`.
     */
    object System : Clock {
        override fun now(): Instant = Instant(java.lang.System.currentTimeMillis())
    }
}
