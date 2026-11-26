data class Name(val value: String)
data class PackageSymbol(val name: Name)
class Sequence<T>

interface PackageScope {
    /**
     * Returns a sequence of [PackageSymbol]s matching [nameFilter] which are a direct subpackage of the scope's package.
     */
    fun getPackageSymbols(nameFilter: (Name) -> Boolean = { true }): Sequence<PackageSymbol>
}
