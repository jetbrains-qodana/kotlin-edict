class KlibModuleMetadata(
    @Deprecated(
        "The module name is going to be dropped in MV=2.6.0 (see https://youtrack.jetbrains.com/issue/KT-87197). " +
                "Use the `unique_name` property from the KLIB manifest instead.",
        level = DeprecationLevel.WARNING,
    )
    val name: String?,
)

class MetadataDumper {
    @Suppress("DEPRECATION") // The name is copied as is until the header is dropped in MV=2.6.0 (KT-87197).
    private fun preprocessMetadataForTests(module: KlibModuleMetadata) = KlibModuleMetadata(
        name = module.name,
    )
}
