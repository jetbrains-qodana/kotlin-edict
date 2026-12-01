package examples.unionresolution

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.resolve.SupertypeSupplier
import org.jetbrains.kotlin.fir.resolve.isBoundedByRichError
import org.jetbrains.kotlin.fir.symbols.impl.FirClassifierSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirTypeAliasSymbol

private fun FirClassifierSymbol<*>.isBoundedByRichError(session: FirSession, supplier: SupertypeSupplier): Boolean =
    when (val classifier = this) {
        is FirTypeAliasSymbol -> supplier.expansionForTypeAlias(classifier.fir, session)?.isBoundedByRichError(session) != false
        else -> false
    }
