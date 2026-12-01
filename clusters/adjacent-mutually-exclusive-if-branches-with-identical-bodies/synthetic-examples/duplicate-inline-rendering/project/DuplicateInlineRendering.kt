class FirAllModifierRenderer(private val staticPolicy: StaticPolicy) : FirModifierRenderer() {
    override fun renderModifiers(memberDeclaration: FirMemberDeclaration) {
        if (memberDeclaration is FirCallableDeclaration && memberDeclaration.isInline) {
            renderModifier("inline")
        }
        if (memberDeclaration is FirClass && memberDeclaration.isInline) {
            renderModifier("inline")
        }
    }
}

abstract class FirModifierRenderer {
    interface StaticPolicy {
        fun renderStatic(memberDeclaration: FirDeclaration): String?
    }

    protected val printer = FirPrinter()

    abstract fun renderModifiers(memberDeclaration: FirMemberDeclaration)

    protected open fun renderModifier(modifier: String?) {
        if (modifier == null) return
        printer.print("$modifier ")
    }
}

class FirPrinter {
    private val output = StringBuilder()

    fun print(text: String) {
        output.append(text)
    }
}

sealed class FirDeclaration

sealed class FirMemberDeclaration : FirDeclaration() {
    abstract val status: FirDeclarationStatus
}

sealed class FirCallableDeclaration : FirMemberDeclaration() {
    abstract override val status: FirCallableDeclarationStatus
}

sealed class FirClassLikeDeclaration : FirMemberDeclaration() {
    abstract override val status: FirClassLikeDeclarationStatus
}

sealed class FirClass : FirClassLikeDeclaration() {
    abstract override val status: FirClassLikeDeclarationStatus
}

class FirCallableStub(override val status: FirCallableDeclarationStatus) : FirCallableDeclaration()
class FirClassStub(override val status: FirClassLikeDeclarationStatus) : FirClass()

interface FirDeclarationStatus
interface FirCallableDeclarationStatus : FirDeclarationStatus {
    val isInline: Boolean
}
interface FirClassLikeDeclarationStatus : FirDeclarationStatus {
    val isInline: Boolean
}

inline val FirCallableDeclaration.isInline: Boolean get() = status.isInline
inline val FirClassLikeDeclaration.isInline: Boolean get() = status.isInline
