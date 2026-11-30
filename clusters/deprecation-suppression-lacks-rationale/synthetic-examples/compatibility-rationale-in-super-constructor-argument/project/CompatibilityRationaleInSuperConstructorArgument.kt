private interface SnapshotOptions

private object DummyOptions : SnapshotOptions

private open class SnapshotConfiguration @Deprecated("Use the snapshot configuration builder", level = DeprecationLevel.ERROR) constructor(
    val options: SnapshotOptions,
)

@Suppress("DEPRECATION_ERROR")
private class SnapshotConfigurationImpl : SnapshotConfiguration(
    /**
     * Required for forward compatibility 2.3 -> 2.4.
     */
    DummyOptions,
)
