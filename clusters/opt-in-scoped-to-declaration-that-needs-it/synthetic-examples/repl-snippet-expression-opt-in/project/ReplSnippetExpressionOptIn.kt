@RequiresOptIn
annotation class PrivateForInline

abstract class FirDeclaration {
    abstract fun <R, D> acceptChildren(visitor: FirDefaultVisitor<R, D>, data: D)
}

sealed class FirClassLikeDeclaration : FirDeclaration()

abstract class FirReplSnippet : FirDeclaration() {
    abstract val symbol: FirReplSnippetSymbol
}

class FirReplSnippetSymbol

abstract class FirDefaultVisitor<out R, in D> {
    abstract fun visitReplSnippet(replSnippet: FirReplSnippet, data: D): R
}

internal abstract class FirSupertypeScopeProvider {
    protected abstract fun replSnippet(declaration: FirClassLikeDeclaration): FirReplSnippetSymbol?
}

open class FirSupertypeResolverVisitor : FirDefaultVisitor<Unit, Any?>() {
    @PrivateForInline
    var replSnippet: FirReplSnippet? = null

    private val scopeProvider = SupertypeResolverScopeProvider()

    @OptIn(PrivateForInline::class)
    inline fun <T> withReplSnippet(replSnippet: FirReplSnippet, body: () -> T): T {
        val original = this.replSnippet
        this.replSnippet = replSnippet
        return try {
            body()
        } finally {
            this.replSnippet = original
        }
    }

    override fun visitReplSnippet(replSnippet: FirReplSnippet, data: Any?) {
        withReplSnippet(replSnippet) {
            visitDeclarationContent(replSnippet, data)
        }
    }

    private fun visitDeclarationContent(declaration: FirDeclaration, data: Any?) {
        declaration.acceptChildren(this, data)
    }

    private inner class SupertypeResolverScopeProvider : FirSupertypeScopeProvider() {
        override fun replSnippet(declaration: FirClassLikeDeclaration): FirReplSnippetSymbol? {
            @OptIn(PrivateForInline::class)
            return replSnippet?.symbol
        }
    }
}
