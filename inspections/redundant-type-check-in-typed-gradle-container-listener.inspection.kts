import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaAnonymousFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaReceiverParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSamConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.isSubtypeOf
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtWhenConditionIsPattern
import org.jetbrains.kotlin.psi.KtWhenExpression

val collectionListenerNames = setOf("all", "configureEach", "whenObjectAdded", "whenObjectRemoved")
val listenerCallables = buildSet {
    for (name in collectionListenerNames) add("org.gradle.api.DomainObjectCollection.$name")
    add("org.gradle.api.tasks.TaskCollection.whenTaskAdded")
}
val listenerNames = collectionListenerNames + "whenTaskAdded"

data class CallArgument(val call: KtCallExpression, val expression: KtExpression, val unwrapped: KtExpression)
data class ListenerArgument(val registration: CallArgument, val sam: CallArgument? = null)
data class TypeCheck(val element: PsiElement, val operand: KtExpression, val typeReference: KtTypeReference, val negated: Boolean)

fun KtExpression.asCallArgument(): CallArgument? {
    var expression: KtExpression = this
    while (expression.parent is KtParenthesizedExpression) {
        ProgressManager.checkCanceled()
        expression = expression.parent as KtParenthesizedExpression
    }
    val argument = expression.parent as? KtValueArgument ?: return null
    val container = argument.parent
    val call = (if (container is KtValueArgumentList) container.parent else container) as? KtCallExpression ?: return null
    return CallArgument(call, expression, this)
}

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtLambdaExpression.asListenerArgument(checkedSamCalls: MutableSet<KtCallExpression>): ListenerArgument? {
    val argument = asCallArgument() ?: return null
    val call = argument.call
    if (call.calleeName() in listenerNames) return ListenerArgument(argument)
    if (!checkedSamCalls.add(call) || call.valueArguments.size != 1) return null

    val qualified = call.parent as? KtDotQualifiedExpression
    val wrapper = if (qualified?.selectorExpression == call) qualified else call
    val registration = wrapper.asCallArgument() ?: return null
    return if (registration.call.calleeName() in listenerNames) ListenerArgument(registration, argument) else null
}

fun KaType.upperBound(): KaType = (this as? KaFlexibleType)?.upperBound ?: this

fun KaType.isGradleAction(): Boolean =
    (upperBound() as? KaClassType)?.classId?.asSingleFqName()?.asString() == "org.gradle.api.Action"

fun directOperand(expression: KtExpression?): KtExpression? = when (val operand = KtPsiUtil.deparenthesize(expression)) {
    is KtNameReferenceExpression, is KtThisExpression -> operand
    else -> null
}

val redundantListenerCheck = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val listeners = mutableMapOf<KtLambdaExpression, ListenerArgument>()
    val checkedSamCalls = mutableSetOf<KtCallExpression>()
    val checks = mutableListOf<TypeCheck>()
    file.accept(object : PsiRecursiveElementWalkingVisitor() {
        var listenerDepth = 0

        override fun visitElement(element: PsiElement) {
            ProgressManager.checkCanceled()
            when (element) {
                is KtLambdaExpression -> element.asListenerArgument(checkedSamCalls)?.let {
                    listeners[element] = it
                    listenerDepth++
                }
                is KtIsExpression -> if (listenerDepth > 0) {
                    val operand = directOperand(element.leftHandSide)
                    val typeReference = element.typeReference
                    if (operand != null && typeReference != null) {
                        checks.add(TypeCheck(element, operand, typeReference, element.isNegated))
                    }
                }
                is KtWhenExpression -> if (listenerDepth > 0) {
                    val subjectVariable = element.subjectVariable
                    val subject = when {
                        subjectVariable == null -> element.subjectExpression
                        subjectVariable.isVar -> null
                        else -> subjectVariable.initializer
                    }
                    val operand = directOperand(subject)
                    if (operand != null) {
                        for (entry in element.entries) {
                            ProgressManager.checkCanceled()
                            for (condition in entry.conditions) {
                                ProgressManager.checkCanceled()
                                val pattern = condition as? KtWhenConditionIsPattern ?: continue
                                val typeReference = pattern.typeReference ?: continue
                                checks.add(TypeCheck(pattern, operand, typeReference, pattern.isNegated))
                            }
                        }
                    }
                }
            }
            super.visitElement(element)
        }

        override fun elementFinished(element: PsiElement) {
            if (element in listeners) listenerDepth--
        }
    })
    if (checks.isEmpty()) return@localInspection

    val problems = analyze(file) {
        val resolvedListeners = mutableMapOf<KtLambdaExpression, Boolean>()
        checks.mapNotNull { check ->
            ProgressManager.checkCanceled()
            val parameter = when (val operand = check.operand) {
                is KtNameReferenceExpression -> operand.mainReference.resolveToSymbol() as? KaValueParameterSymbol
                is KtThisExpression -> when (val receiver = operand.instanceReference.mainReference.resolveToSymbol()) {
                    is KaReceiverParameterSymbol -> receiver
                    is KaAnonymousFunctionSymbol -> receiver.receiverParameter
                    else -> null
                }
                else -> null
            } ?: return@mapNotNull null
            val function = when (parameter) {
                is KaValueParameterSymbol -> parameter.containingSymbol as? KaAnonymousFunctionSymbol
                is KaReceiverParameterSymbol -> parameter.owningCallableSymbol as? KaAnonymousFunctionSymbol
                else -> null
            }
            val lambda = (function?.psi as? KtFunctionLiteral)?.parent as? KtLambdaExpression ?: return@mapNotNull null
            val argument = listeners[lambda] ?: return@mapNotNull null
            val isListener = resolvedListeners.getOrPut(lambda) {
                val registration = argument.registration
                val resolved = registration.call.resolveToCall()?.successfulFunctionCallOrNull() ?: return@getOrPut false
                val mapping = resolved.valueArgumentMapping
                val signature = (mapping[registration.expression] ?: mapping[registration.unwrapped])
                    ?: return@getOrPut false
                if (!signature.returnType.isGradleAction()) return@getOrPut false
                val symbol = resolved.symbol
                val registeredListener = symbol.callableId?.asSingleFqName()?.asString() in listenerCallables || symbol.allOverriddenSymbols.any {
                    it.callableId?.asSingleFqName()?.asString() in listenerCallables
                }
                if (!registeredListener) return@getOrPut false

                val sam = argument.sam ?: return@getOrPut true
                val constructor = sam.call.resolveToCall()?.successfulFunctionCallOrNull() ?: return@getOrPut false
                val constructorSymbol = constructor.symbol as? KaSamConstructorSymbol ?: return@getOrPut false
                if (!constructorSymbol.returnType.isGradleAction()) return@getOrPut false
                val constructorMapping = constructor.valueArgumentMapping
                sam.expression in constructorMapping || sam.unwrapped in constructorMapping
            }
            if (!isListener) return@mapNotNull null

            val guaranteedType = parameter.returnType.upperBound()
            val testedType = check.typeReference.type as? KaClassType ?: return@mapNotNull null
            if (guaranteedType.isSubtypeOf(testedType)) check else null
        }
    }
    for (check in problems) {
        ProgressManager.checkCanceled()
        val outcome = if (check.negated) "false" else "true"
        inspection.registerProblem(check.element, "This type check on the Gradle collection listener element is always $outcome")
    }
}

listOf(
    InspectionKts(
        id = "redundant-type-check-in-typed-gradle-container-listener",
        language = "kotlin",
        localTool = redundantListenerCheck,
        name = "Redundant type check in a Gradle collection listener",
        htmlDescription = """
            <html><body>
            Reports <code>is</code> or <code>!is</code> checks, including <code>when</code> patterns,
            on a Gradle collection listener's lambda element
            when the element's declared type, including its nullability, already guarantees that it matches the tested type.
            Use the listener element directly instead of checking its type again.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    )
)
