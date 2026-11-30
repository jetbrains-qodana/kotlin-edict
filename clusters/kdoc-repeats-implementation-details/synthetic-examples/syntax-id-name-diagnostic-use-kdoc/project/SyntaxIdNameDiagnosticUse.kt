package org.jetbrains.kotlin.fir.syntax

import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.fir.NoMutableState
import org.jetbrains.kotlin.syntax.SyntaxId

@NoMutableState
abstract class FirSyntaxComponent<T> : FirSessionComponent {
    /**
     * The name of the node type or token with this [SyntaxId], e.g., `private` or `class`.
     * It's used, for instance, to render modifiers in diagnostics.
     *
     * TODO: KT-91973
     */
    abstract val SyntaxId.name: String
}
