package org.jetbrains.kotlin.analysis.api.fir.annotations

import org.jetbrains.kotlin.name.*
import org.jetbrains.kotlin.name.ClassId

private fun exampleEnumEntryId(expectedEnumClassId: ClassId, enumName: String): CallableId =
    CallableId(classId = expectedEnumClassId, callableName = Name.identifier(enumName))
