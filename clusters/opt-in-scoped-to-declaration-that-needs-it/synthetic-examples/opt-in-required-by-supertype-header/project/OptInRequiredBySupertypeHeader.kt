package edict.examples.previewsubclassheader

@RequiresOptIn
annotation class PreviewRenderer

@SubclassOptInRequired(PreviewRenderer::class)
interface Renderer {
    fun render(): String
}

@PreviewRenderer
fun renderPreview(): String = "Preview"

@OptIn(PreviewRenderer::class)
class DashboardRenderer : Renderer {
    override fun render(): String = renderPreview()

    fun title(): String = "Dashboard"
}
