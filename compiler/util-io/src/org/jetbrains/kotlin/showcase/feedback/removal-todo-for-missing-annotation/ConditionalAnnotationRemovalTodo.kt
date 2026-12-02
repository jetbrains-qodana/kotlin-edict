package org.jetbrains.kotlin.showcase.feedback.removalTodoForMissingAnnotation

annotation class WasmSmokeTest

@WasmSmokeTest // TODO remove @OptIn once the minimum compiler version supports this API.
fun checkWasmBuild() {}
