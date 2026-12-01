package org.jetbrains.kotlin.utils

import java.lang.reflect.Field

fun Field.getSafe(obj: Any?): Any? = try {
    val oldIsAccessible = isAccessible
    try {
        isAccessible = true
        get(obj)
    } finally {
        isAccessible = oldIsAccessible
    }
} catch (failure: Throwable) {
    null
}
