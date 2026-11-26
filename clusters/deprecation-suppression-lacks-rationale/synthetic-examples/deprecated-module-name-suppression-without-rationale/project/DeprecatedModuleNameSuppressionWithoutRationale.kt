class KlibModuleMetadata(
    @Deprecated("Use the unique name from the library manifest instead")
    val name: String?,
)

class MetadataDumper {
    @Suppress("DEPRECATION")
    private fun preprocessMetadataForTests(module: KlibModuleMetadata) = KlibModuleMetadata(
        name = module.name,
    )
}
