interface KaDeclarationRenderer

object KaDeclarationRendererForSource {
    object WITH_QUALIFIED_NAMES : KaDeclarationRenderer
}

class KaDeclarationSymbol

/**
 * Renders the given [KaDeclarationSymbol] to a string using the default rendering strategy
 * ([KaDeclarationRendererForSource.WITH_QUALIFIED_NAMES]).
 */
fun KaDeclarationSymbol.render(): String =
    render(KaDeclarationRendererForSource.WITH_QUALIFIED_NAMES)

private fun KaDeclarationSymbol.render(renderer: KaDeclarationRenderer): String = renderer.toString()
