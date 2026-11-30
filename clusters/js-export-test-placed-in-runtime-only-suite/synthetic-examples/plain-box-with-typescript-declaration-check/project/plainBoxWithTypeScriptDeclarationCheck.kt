// CHECK_TYPESCRIPT_DECLARATIONS
// RUN_PLAIN_BOX_FUNCTION

// MODULE: lib
// FILE: lib.kt
import kotlin.js.JsExport

@JsExport
fun greeting(): String = "OK"

/*
// FILE: main.js
function box() { return this.lib.greeting(); }
*/
