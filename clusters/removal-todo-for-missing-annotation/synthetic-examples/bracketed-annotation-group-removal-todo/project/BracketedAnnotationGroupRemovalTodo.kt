annotation class WasmSmokeTest
annotation class PackageManagerTest

@[WasmSmokeTest PackageManagerTest] // TODO remove @OptIn.
fun checkWasmPackageManager() {}
