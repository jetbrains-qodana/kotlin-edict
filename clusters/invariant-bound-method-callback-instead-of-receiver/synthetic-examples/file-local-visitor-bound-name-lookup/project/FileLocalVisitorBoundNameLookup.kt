private class SignatureParserVisitor(
    private val resolveQualifiedName: (String) -> KaptTreeMaker.ResolvedQualifiedName,
) : SignatureVisitor() {
    val classNames = mutableListOf<String>()

    override fun visitClassType(name: String) {
        classNames += resolveQualifiedName(name).classInfo
    }
}

class SignatureParser(private val converter: StubConverter) {
    fun parseType(signature: String): List<String> {
        val parser = SignatureParserVisitor(converter.treeMaker::resolveQualifiedName)
        SignatureReader(signature).acceptType(parser)
        return parser.classNames
    }

    fun parse(signature: String): List<String> {
        val parser = SignatureParserVisitor(converter.treeMaker::resolveQualifiedName)
        SignatureReader(signature).accept(parser)
        return parser.classNames
    }
}

class StubConverter(val treeMaker: KaptTreeMaker)

class KaptTreeMaker {
    data class ResolvedQualifiedName(val classInfo: String)

    fun resolveQualifiedName(internalName: String): ResolvedQualifiedName =
        ResolvedQualifiedName(internalName.replace('/', '.'))
}

private abstract class SignatureVisitor {
    abstract fun visitClassType(name: String)
}

private class SignatureReader(private val signature: String) {
    fun acceptType(visitor: SignatureVisitor) {
        visitor.visitClassType(signature)
    }

    fun accept(visitor: SignatureVisitor) {
        signature.split(';').filter { it.isNotEmpty() }.forEach(visitor::visitClassType)
    }
}
