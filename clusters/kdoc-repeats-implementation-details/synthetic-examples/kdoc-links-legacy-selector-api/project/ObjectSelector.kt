package org.jetbrains.kotlin.backend.konan.objcexport

class KaClassSymbol(val name: String)

class ObjCExportNamerImpl {
    fun getObjectInstanceSelector(objectSymbol: KaClassSymbol): String = objectSymbol.name.replaceFirstChar(Char::lowercaseChar)
}

class ObjCExportContext {
    private fun getObjCClassName(objectSymbol: KaClassSymbol): String = objectSymbol.name

    /**
     * [org.jetbrains.kotlin.backend.konan.objcexport.ObjCExportNamerImpl.getObjectInstanceSelector]
     */
    fun getObjectInstanceSelector(objectSymbol: KaClassSymbol): String =
        getObjCClassName(objectSymbol).replaceFirstChar(Char::lowercaseChar)
}
