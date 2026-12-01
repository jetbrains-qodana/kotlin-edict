package examples.unionresolution

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.utils.isRichError
import org.jetbrains.kotlin.fir.resolve.SupertypeSupplier
import org.jetbrains.kotlin.fir.resolve.isBoundedByRichError
import org.jetbrains.kotlin.fir.symbols.impl.FirClassifierSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirTypeAliasSymbol

private fun FirClassifierSymbol<*>.isBoundedByRichError(session: FirSession, supertypeSupplier: SupertypeSupplier): Boolean {
    if (this is FirTypeAliasSymbol) {
        return supertypeSupplier.expansionForTypeAlias(fir, session)?.isBoundedByRichError(session) != false
    }
    return this is FirRegularClassSymbol && isRichError
}
