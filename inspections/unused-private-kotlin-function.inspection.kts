import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.KaTypeArgumentWithVariance
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtSimpleNameExpression
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.types.Variance

fun walkFile(file: PsiFile, enter: (PsiElement) -> Unit, leave: (PsiElement) -> Unit = {}) {
    var element = file.firstChild ?: return
    while (true) {
        ProgressManager.checkCanceled()
        enter(element)
        val child = element.firstChild
        if (child != null) {
            element = child
            continue
        }
        while (true) {
            leave(element)
            val sibling = element.nextSibling
            if (sibling != null) {
                element = sibling
                break
            }
            val parent = element.parent ?: return
            if (parent === file) return
            element = parent
        }
    }
}

fun KaType.className(): String? = (this as? KaClassType)?.classId?.asFqNameString()

fun KaType.hasUnknownJvmClass(): Boolean = this is KaErrorType || (this is KaClassType && symbol.isExpect)

fun couldBeEntryPoint(function: KtNamedFunction): Boolean {
    if (function.typeParameters.isNotEmpty()) return false
    return analyze(function) {
        val symbol = function.symbol as? KaNamedFunctionSymbol ?: return@analyze true
        val parameters = buildList {
            symbol.receiverParameter?.let { add(it.returnType) }
            symbol.contextParameters.mapTo(this) { it.returnType }
            symbol.valueParameters.mapTo(this) { it.returnType }
        }
        val parameter = when (parameters.size) {
            0 -> null
            1 -> parameters.single().fullyExpandedType
            else -> return@analyze false
        }
        if (parameter != null && parameter !is KaErrorType) {
            if (parameter.className() != "kotlin.Array") return@analyze false
            val argument = (parameter as KaClassType).typeArguments.singleOrNull()
                as? KaTypeArgumentWithVariance ?: return@analyze false
            if (argument.variance == Variance.IN_VARIANCE) return@analyze false
            val elementType = argument.type.fullyExpandedType
            if (elementType !is KaErrorType && elementType.className() != "kotlin.String") return@analyze false
        }
        val returnType = symbol.returnType.fullyExpandedType
        returnType is KaErrorType || (returnType.isUnitType && !returnType.isMarkedNullable)
    }
}

fun couldBeSerializationHook(function: KtNamedFunction, owner: KtClassOrObject, name: String): Boolean {
    val streamTypeName = when (name) {
        "readObject" -> "java.io.ObjectInputStream"
        "writeObject" -> "java.io.ObjectOutputStream"
        "readObjectNoData", "readResolve", "writeReplace" -> null
        else -> return false
    }
    val isReplacementHook = name == "readResolve" || name == "writeReplace"
    if (function.receiverTypeReference != null || function.hasModifier(KtTokens.SUSPEND_KEYWORD)) return false
    if (function.valueParameters.size != (if (streamTypeName == null) 0 else 1)) return false
    return analyze(function) {
        val symbol = function.symbol as? KaNamedFunctionSymbol ?: return@analyze true
        if (symbol.contextParameters.isNotEmpty()) return@analyze false
        if (streamTypeName != null) {
            val streamType = symbol.valueParameters.single().returnType.fullyExpandedType
            if (!streamType.hasUnknownJvmClass() && streamType !is KaTypeParameterType && streamType.className() != streamTypeName) {
                return@analyze false
            }
        }
        val returnType = symbol.returnType.fullyExpandedType
        if (returnType !is KaErrorType) {
            if (isReplacementHook) {
                if (returnType !is KaTypeParameterType && returnType.className() != "kotlin.Any") return@analyze false
            } else if (!returnType.isUnitType) {
                return@analyze false
            }
        }
        val ownerSymbol = owner.symbol as? KaClassSymbol ?: return@analyze true
        val ownerType = ownerSymbol.defaultType
        if (!isReplacementHook && ownerType.isSubtypeOf(ClassId.topLevel(FqName("java.io.Externalizable")))) {
            return@analyze false
        }
        ownerType.isSubtypeOf(ClassId.topLevel(FqName("java.io.Serializable"))) || ownerSymbol.isExpect ||
            ownerSymbol.superTypes.any { it.fullyExpandedType.hasUnknownJvmClass() } ||
            ownerType.allSupertypes.any { it.fullyExpandedType.hasUnknownJvmClass() }
    }
}

fun isCandidate(function: KtNamedFunction, name: String): Boolean {
    val container = function.parent
    if (container !is KtFile && container !is KtClassBody) return false
    if (!function.hasModifier(KtTokens.PRIVATE_KEYWORD) || !function.hasBody()) return false
    if (function.annotationEntries.isNotEmpty() ||
        function.hasModifier(KtTokens.OPERATOR_KEYWORD) ||
        function.hasModifier(KtTokens.OVERRIDE_KEYWORD) ||
        function.hasModifier(KtTokens.ACTUAL_KEYWORD)
    ) return false
    if (container is KtFile && name == "main" && couldBeEntryPoint(function)) return false
    val owner = (container as? KtClassBody)?.parent as? KtClassOrObject
    return owner == null || !couldBeSerializationHook(function, owner, name)
}

val unusedPrivateKotlinFunction = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val candidates = linkedMapOf<KtNamedFunction, String>()
    val names = hashSetOf<String>()
    walkFile(file, enter = { element ->
        if (element is KtNamedFunction) {
            val name = element.name
            if (name != null && isCandidate(element, name)) {
                candidates[element] = name
                names.add(name)
            }
        }
    })
    if (candidates.isEmpty()) return@localInspection

    val containingCandidates = hashSetOf<KtNamedFunction>()
    val referenced = hashSetOf<KtNamedFunction>()
    val uncertainNames = hashSetOf<String>()
    walkFile(file, enter = checkReference@{ element ->
        if (element is KtNamedFunction && element in candidates) {
            containingCandidates.add(element)
        }
        if (element !is KtNameReferenceExpression && element !is KtOperationReferenceExpression) return@checkReference
        val expression = element as KtSimpleNameExpression
        val name = expression.getReferencedName()
        if (name !in names || name in uncertainNames) return@checkReference

        val references = expression.references
        if (references.isEmpty()) uncertainNames.add(name)
        for (reference in references) {
            val target = reference.resolve()
            if (target == null) {
                uncertainNames.add(name)
            } else if (target is KtNamedFunction && target in candidates && target !in containingCandidates) {
                referenced.add(target)
            }
        }
    }, leave = { element ->
        if (element is KtNamedFunction) containingCandidates.remove(element)
    })

    for ((function, name) in candidates) {
        if (function in referenced || name in uncertainNames) continue
        val identifier = function.nameIdentifier ?: continue
        inspection.registerProblem(identifier, "Private function has no code references outside its own declaration")
    }
}

listOf(
    InspectionKts(
        id = "unused-private-kotlin-function",
        language = "kotlin",
        localTool = unusedPrivateKotlinFunction,
        name = "Private Kotlin function without references",
        htmlDescription = """
            <html><body>
            Reports private top-level and member Kotlin functions without a code reference elsewhere in the same file.
            References back to the function from its own declaration, such as recursive calls, do not count.
            Annotated functions, operators, possible top-level entry points, and possible JVM serialization callbacks are skipped.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
