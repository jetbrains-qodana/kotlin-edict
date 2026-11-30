package edict.examples.typeexpansion

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.name.ClassId

fun actualClassId(type: ConeKotlinType, actualSession: FirSession): ClassId? =
    type.fullyExpandedType(actualSession).classId
