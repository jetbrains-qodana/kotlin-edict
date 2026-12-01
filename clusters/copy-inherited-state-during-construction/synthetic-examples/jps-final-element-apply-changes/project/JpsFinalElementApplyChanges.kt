private abstract class JpsElementBase<Self : JpsElementBase<Self>> {
    @Deprecated("Deprecated by IJ platform, don't use it")
    abstract fun createCopy(): Self

    @Deprecated("Deprecated by IJ platform, don't use it")
    abstract fun applyChanges(modified: Self)
}

private class KotlinFacetSettings

private class JpsKotlinFacetModuleExtension(settings: KotlinFacetSettings) : JpsElementBase<JpsKotlinFacetModuleExtension>() {
    var settings = settings
        private set

    @Deprecated("Deprecated by IJ platform, don't use it")
    override fun createCopy() = JpsKotlinFacetModuleExtension(settings)

    @Deprecated("Deprecated by IJ platform, don't use it")
    override fun applyChanges(modified: JpsKotlinFacetModuleExtension) {
        this.settings = modified.settings
    }
}
