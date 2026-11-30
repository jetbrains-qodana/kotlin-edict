// RUN_PLAIN_BOX_FUNCTION
// MODULE: lib
// FILE: lib.kt
@file:JsExport

import kotlin.js.JsExport

fun greeting(): String = "OK"

/*
// FILE: main.js
function box() { return this.lib.greeting(); }
*/
