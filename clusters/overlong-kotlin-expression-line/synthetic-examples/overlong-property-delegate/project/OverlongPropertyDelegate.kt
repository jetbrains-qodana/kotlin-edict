class IrBuiltInsOverSymbolFinder : IrBuiltIns {
    override val noWhenBranchMatchedExceptionSymbol: IrSimpleFunctionSymbol by IrSyntheticProvider.noWhenBranchMatchedException.functionSymbol()
}

interface IrBuiltIns {
    val noWhenBranchMatchedExceptionSymbol: IrSimpleFunctionSymbol
}

class IrSimpleFunctionSymbol(val name: String)

object IrSyntheticProvider {
    val noWhenBranchMatchedException = SyntheticFunction("noWhenBranchMatchedException")
}

class SyntheticFunction(private val name: String) {
    fun functionSymbol(): Lazy<IrSimpleFunctionSymbol> = lazy { IrSimpleFunctionSymbol(name) }
}
