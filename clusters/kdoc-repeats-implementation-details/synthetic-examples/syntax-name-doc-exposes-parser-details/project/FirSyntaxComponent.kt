package org.jetbrains.kotlin.fir.syntax

import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.fir.NoMutableState
import org.jetbrains.kotlin.syntax.SyntaxId

@NoMutableState
abstract class FirSyntaxComponent<T> : FirSessionComponent {
    /**
     * The name of the syntax element or token identified by this [SyntaxId], e.g., `inner`, `class` or `sealed`.
     *
     * It is taken from the `debugName` of the parser's element type: `IElementType` for PSI and LightTree, `SyntaxElementType` for KMP.
     * Despite the property's name, `debugName` is not only used for debugging: checkers use it to render keywords in diagnostics.
     *
     * In the future, the names can be defined in `core:language.syntax` next to the syntax identifiers,
     * so that they don't depend on a concrete parser and are the same for all concrete syntax element definitions.
     */
    abstract val SyntaxId.name: String
}
