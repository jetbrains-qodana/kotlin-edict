package examples.unionresolution

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.FirResolvedTypeRef
import org.jetbrains.kotlin.fir.types.FirUnionTypeRef
import org.jetbrains.kotlin.fir.types.coneType

private fun resolveUnionComponents(typeRef: FirUnionTypeRef, session: FirSession, expandTypeAliases: Boolean): List<ConeKotlinType> =
    typeRef.types.map { component ->
        if (expandTypeAliases) component.coneType else (component as FirResolvedTypeRef).coneType.fullyExpandedType(session)
    }
