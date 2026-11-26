internal const val ARRAY_OF_NAME = "arrayOf"

class IrFunction(val name: String)

private fun IrFunction.isArrayOf(): Boolean =
    name == ARRAY_OF_NAME