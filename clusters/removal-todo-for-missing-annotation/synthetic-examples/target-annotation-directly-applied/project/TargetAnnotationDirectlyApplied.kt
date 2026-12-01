annotation class WasmSmokeTest
annotation class Disabled

@WasmSmokeTest // TODO remove @Disabled.
@Disabled
fun checkPackageManagerDownload() {}
